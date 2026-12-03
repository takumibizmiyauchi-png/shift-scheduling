package shift.scheduling.shift_scheduling.timerecord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import shift.scheduling.shift_scheduling.audit.AuditAction;
import shift.scheduling.shift_scheduling.audit.AuditLogRepository;
import shift.scheduling.shift_scheduling.audit.AuditResult;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.common.TimeConfig;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeForm;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.employee.EmployeeService;
import shift.scheduling.shift_scheduling.employee.Role;
import shift.scheduling.shift_scheduling.shift.ShiftRepository;
import shift.scheduling.shift_scheduling.shift.ShiftService;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeService;
import shift.scheduling.shift_scheduling.support.MutableClock;
import shift.scheduling.shift_scheduling.support.TestClockConfig;

/** 出勤登録(F06)のテスト。時計は 2026-12-01 9:00(日本時間)から始まる。 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class ClockTest {

	private static final AtomicInteger SEQ = new AtomicInteger();
	private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "test");
	private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private MutableClock clock;
	@Autowired
	private ClockService clockService;
	@Autowired
	private TimeRecordRepository timeRecordRepository;
	@Autowired
	private EmployeeService employeeService;
	@Autowired
	private EmployeeRepository employeeRepository;
	@Autowired
	private ShiftService shiftService;
	@Autowired
	private ShiftRepository shiftRepository;
	@Autowired
	private ShiftTypeService shiftTypeService;
	@Autowired
	private AuditLogRepository auditLogRepository;

	@BeforeEach
	void resetClock() {
		clock.setInstant(TestClockConfig.BASE_TIME);
	}

	private Employee newStaff() {
		EmployeeForm f = new EmployeeForm();
		f.setEmployeeCode("C" + SEQ.incrementAndGet() + "-" + (System.nanoTime() % 100000));
		f.setName("打刻 太郎");
		f.setHireDate(LocalDate.of(2026, 4, 1));
		f.setPassword("password123");
		return employeeService.create(f);
	}

	private void assign(Employee e, LocalDate date, String typeName) {
		Long typeId = shiftTypeService.findAll().stream().filter(t -> t.getName().equals(typeName)).findFirst().orElseThrow().getId();
		shiftService.change(e.getId(), date, typeId, employeeRepository.findByEmployeeCode("A001").orElseThrow(), CLIENT);
	}

	private long audits(Employee e, AuditAction action, AuditResult result) {
		return auditLogRepository.findByAttemptedEmployeeCodeOrderByIdAsc(e.getEmployeeCode()).stream()
				.filter(l -> l.getAction() == action && l.getResult() == result).count();
	}

	@Test
	@DisplayName("未出勤 → 出勤済み → 退勤済み と状態が進み、時刻はサーバー時刻になる")
	void stateTransitions() {
		Employee e = newStaff();
		assertThat(clockService.status(e.getId()).state()).isEqualTo(ClockState.NOT_CLOCKED_IN);

		TimeRecord in = clockService.clockIn(e.getId(), CLIENT);
		assertThat(in.getRecordedAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 9, 0));
		assertThat(clockService.status(e.getId()).state()).isEqualTo(ClockState.CLOCKED_IN);

		clock.advance(Duration.ofHours(8));
		TimeRecord out = clockService.clockOut(e.getId(), CLIENT);
		assertThat(out.getRecordedAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 17, 0));
		assertThat(out.getWorkDate()).isEqualTo(DAY);
		ClockService.ClockStatus s = clockService.status(e.getId());
		assertThat(s.state()).isEqualTo(ClockState.DONE);
		assertThat(s.records()).hasSize(2);
		assertThat(audits(e, AuditAction.CLOCK_IN, AuditResult.SUCCESS)).isEqualTo(1);
		assertThat(audits(e, AuditAction.CLOCK_OUT, AuditResult.SUCCESS)).isEqualTo(1);
	}

	@Test
	@DisplayName("不正な打刻は拒否され、失敗が監査ログに残る(二重出勤・出勤前の退勤・完了後の出勤)")
	void invalidPunchesRejected() {
		Employee e = newStaff();
		assertThatThrownBy(() -> clockService.clockOut(e.getId(), CLIENT)).isInstanceOf(IllegalStateException.class);
		clockService.clockIn(e.getId(), CLIENT);
		assertThatThrownBy(() -> clockService.clockIn(e.getId(), CLIENT)).hasMessageContaining("出勤済み");
		clockService.clockOut(e.getId(), CLIENT);
		assertThatThrownBy(() -> clockService.clockIn(e.getId(), CLIENT)).hasMessageContaining("完了");
		assertThatThrownBy(() -> clockService.clockOut(e.getId(), CLIENT)).isInstanceOf(IllegalStateException.class);

		assertThat(audits(e, AuditAction.CLOCK_IN, AuditResult.FAILURE)).isEqualTo(2);
		assertThat(audits(e, AuditAction.CLOCK_OUT, AuditResult.FAILURE)).isEqualTo(2);
		assertThat(timeRecordRepository.findByEmployeeIdAndWorkDateOrderByRecordedAtAscIdAsc(e.getId(), DAY)).hasSize(2);
	}

	@Test
	@DisplayName("シフトが勤務ならシフトに紐づき、未登録・休日は予定外出勤(紐づけなし)")
	void shiftLinking() {
		Employee planned = newStaff();
		assign(planned, DAY, "通常");
		TimeRecord p = clockService.clockIn(planned.getId(), CLIENT);
		assertThat(p.getShiftId()).isEqualTo(shiftRepository.findByEmployeeIdAndWorkDate(planned.getId(), DAY).orElseThrow().getId());
		assertThat(clockService.status(planned.getId()).unplanned()).isFalse();

		Employee none = newStaff();
		assertThat(clockService.status(none.getId()).unplanned()).isTrue();
		assertThat(clockService.clockIn(none.getId(), CLIENT).getShiftId()).isNull();

		Employee off = newStaff();
		assign(off, DAY, "休日");
		assertThat(clockService.status(off.getId()).unplanned()).isTrue();
		assertThat(clockService.clockIn(off.getId(), CLIENT).getShiftId()).isNull();
	}

	@Test
	@DisplayName("夜勤は日付が変わっても退勤でき、退勤は出勤日に紐づく")
	void overnight() {
		Employee e = newStaff();
		assign(e, DAY, "夜勤");
		clock.setInstant(LocalDateTime.of(2026, 12, 1, 20, 0).atZone(TimeConfig.ZONE).toInstant());
		clockService.clockIn(e.getId(), CLIENT);

		clock.setInstant(LocalDateTime.of(2026, 12, 2, 5, 0).atZone(TimeConfig.ZONE).toInstant());
		ClockService.ClockStatus s = clockService.status(e.getId());
		assertThat(s.state()).isEqualTo(ClockState.CLOCKED_IN);
		assertThat(s.workDate()).isEqualTo(DAY);
		assertThat(s.shiftType().getName()).isEqualTo("夜勤");

		TimeRecord out = clockService.clockOut(e.getId(), CLIENT);
		assertThat(out.getWorkDate()).isEqualTo(DAY);
		assertThat(out.getRecordedAt()).isEqualTo(LocalDateTime.of(2026, 12, 2, 5, 0));

		// 翌日の勤務は、改めて出勤できる
		clock.setInstant(LocalDateTime.of(2026, 12, 2, 9, 0).atZone(TimeConfig.ZONE).toInstant());
		assertThat(clockService.status(e.getId()).state()).isEqualTo(ClockState.NOT_CLOCKED_IN);
	}

	@Test
	@DisplayName("退職後・無効の従業員は出勤できない")
	void notEmployed() {
		Employee e = newStaff();
		employeeService.toggleEnabled(e.getId(), "A001");
		assertThatThrownBy(() -> clockService.clockIn(e.getId(), CLIENT)).hasMessageContaining("在籍期間外");
	}

	@Test
	@DisplayName("画面は状態に応じたボタンだけを出し、CSRFなしの打刻は拒否される")
	void screen() throws Exception {
		Employee e = newStaff();
		LoginUser login = new LoginUser(e.getId(), e.getEmployeeCode(), e.getName(), "x", Role.STAFF, true, false);

		mockMvc.perform(get("/clock").with(user(login))).andExpect(status().isOk())
				.andExpect(content().string(containsString("/clock/in")))
				.andExpect(content().string(not(containsString("/clock/out"))))
				.andExpect(content().string(containsString("予定外出勤")));

		mockMvc.perform(post("/clock/in").with(user(login))).andExpect(status().isForbidden());
		mockMvc.perform(post("/clock/in").with(user(login)).with(csrf())).andExpect(redirectedUrl("/clock"));

		mockMvc.perform(get("/clock").with(user(login))).andExpect(status().isOk())
				.andExpect(content().string(containsString("/clock/out")))
				.andExpect(content().string(not(containsString("/clock/in"))));

		// 二重押しはエラー表示で戻り、打刻は増えない
		mockMvc.perform(post("/clock/in").with(user(login)).with(csrf())).andExpect(redirectedUrl("/clock"));
		assertThat(timeRecordRepository.findByEmployeeIdAndWorkDateOrderByRecordedAtAscIdAsc(e.getId(), DAY)).hasSize(1);

		mockMvc.perform(post("/clock/out").with(user(login)).with(csrf())).andExpect(redirectedUrl("/clock"));
		mockMvc.perform(get("/clock").with(user(login))).andExpect(content().string(containsString("本日の打刻は完了")));
	}
}
