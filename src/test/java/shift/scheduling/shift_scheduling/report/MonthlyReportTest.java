package shift.scheduling.shift_scheduling.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import shift.scheduling.shift_scheduling.attendance.AttendanceService;
import shift.scheduling.shift_scheduling.attendance.DailyAttendance;
import shift.scheduling.shift_scheduling.attendance.DailyAttendanceRepository;
import shift.scheduling.shift_scheduling.audit.AuditAction;
import shift.scheduling.shift_scheduling.audit.AuditLogRepository;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.common.TimeConfig;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeForm;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.employee.EmployeeService;
import shift.scheduling.shift_scheduling.employee.Role;
import shift.scheduling.shift_scheduling.shift.ShiftService;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeService;
import shift.scheduling.shift_scheduling.support.MutableClock;
import shift.scheduling.shift_scheduling.support.TestClockConfig;
import shift.scheduling.shift_scheduling.timerecord.ClockService;

/** 月次集計・CSV・月次の締め(手順7)のテスト。他のテストと干渉しないよう、2031年の月と専用の従業員を使う。 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class MonthlyReportTest {

	private static final AtomicInteger SEQ = new AtomicInteger();
	private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "test");
	private static final YearMonth MONTH = YearMonth.of(2031, 3);
	private static final LocalDate DAY = LocalDate.of(2031, 3, 3);

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private MutableClock clock;
	@Autowired
	private ClockService clockService;
	@Autowired
	private AttendanceService attendanceService;
	@Autowired
	private DailyAttendanceRepository repository;
	@Autowired
	private MonthlyReportService reportService;
	@Autowired
	private MonthlyClosingService closingService;
	@Autowired
	private MonthlyClosingRepository closingRepository;
	@Autowired
	private EmployeeService employeeService;
	@Autowired
	private EmployeeRepository employeeRepository;
	@Autowired
	private ShiftService shiftService;
	@Autowired
	private ShiftTypeService shiftTypeService;
	@Autowired
	private AuditLogRepository auditLogRepository;

	@BeforeEach
	void resetClock() {
		at(DAY, 9, 0);
	}

	private void at(LocalDate d, int h, int m) {
		clock.setInstant(LocalDateTime.of(d, LocalTime.of(h, m)).atZone(TimeConfig.ZONE).toInstant());
	}

	private Employee newEmployee(String name) {
		EmployeeForm f = new EmployeeForm();
		f.setEmployeeCode("R" + SEQ.incrementAndGet() + "-" + (System.nanoTime() % 100000));
		f.setName(name);
		f.setRole(Role.STAFF);
		f.setHireDate(LocalDate.of(2026, 4, 1));
		f.setPassword("password123");
		return employeeService.create(f);
	}

	private static LoginUser login(Employee e) {
		return new LoginUser(e.getId(), e.getEmployeeCode(), e.getName(), "x", e.getRole(), true, false);
	}

	private Employee admin() {
		return employeeRepository.findByEmployeeCode("A001").orElseThrow();
	}

	private void assign(Employee e, LocalDate date, String typeName) {
		Long id = shiftTypeService.findAll().stream().filter(t -> t.getName().equals(typeName)).findFirst().orElseThrow().getId();
		shiftService.change(e.getId(), date, id, admin(), CLIENT);
	}

	/** 8:00〜17:00 の出勤を打刻し、承認待ちの日報を作る。 */
	private DailyAttendance punch(Employee e, LocalDate date) {
		at(date, 8, 0);
		clockService.clockIn(e.getId(), CLIENT);
		at(date, 17, 0);
		clockService.clockOut(e.getId(), CLIENT);
		return repository.findByEmployeeIdAndWorkDate(e.getId(), date).orElseThrow();
	}

	private long audits(AuditAction action) {
		return auditLogRepository.findByAttemptedEmployeeCodeOrderByIdAsc("A001").stream()
				.filter(l -> l.getAction() == action).count();
	}

	private MonthlyReportService.Row row(Employee e) {
		return reportService.summary(MONTH).rows().stream().filter(r -> r.employeeId().equals(e.getId())).findFirst().orElseThrow();
	}

	@Test
	@DisplayName("集計は承認済みの日報だけ。承認待ちは未承認として数える")
	void onlyApprovedIsCounted() {
		Employee e = newEmployee("集計 太郎");
		assign(e, DAY, "通常");
		assign(e, DAY.plusDays(1), "通常");
		DailyAttendance a = punch(e, DAY);
		punch(e, DAY.plusDays(1));

		assertThat(row(e).workDays()).isZero();
		attendanceService.approve(a.getId(), admin(), CLIENT);
		MonthlyReportService.Row r = row(e);
		assertThat(r.workDays()).isEqualTo(1);
		assertThat(r.workMinutes()).isEqualTo(480);
		assertThat(r.overtimeMinutes()).isZero();
		assertThat(reportService.summary(MONTH).pendingCount()).isGreaterThanOrEqualTo(1);
	}

	@Test
	@DisplayName("有給と欠勤(勤務の予定があって日報が無い日)の日数")
	void paidLeaveAndAbsence() {
		Employee e = newEmployee("休み 花子");
		assign(e, DAY, "通常");              // 日報なし → 欠勤
		assign(e, DAY.plusDays(1), "有給");  // 有給
		at(DAY.plusDays(10), 9, 0);          // 月の途中に「今日」を置く
		MonthlyReportService.Row r = row(e);
		assertThat(r.absentDays()).isEqualTo(1);
		assertThat(r.paidLeaveDays()).isEqualTo(1);
	}

	@Test
	@DisplayName("承認待ちが残る月はCSVを出力できず、拒否も監査ログに残る")
	void csvBlockedWhenPending() {
		Employee e = newEmployee("保留 次郎");
		assign(e, DAY, "通常");
		punch(e, DAY);
		long before = audits(AuditAction.CSV_EXPORT);
		assertThatThrownBy(() -> reportService.exportCsv(MONTH, admin(), CLIENT))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("承認待ち");
		assertThat(audits(AuditAction.CSV_EXPORT)).isEqualTo(before + 1);
	}

	@Test
	@DisplayName("CSVはBOM付きUTF-8で、見出しと1従業員1行(分の整数)")
	void csvFormat() {
		Employee e = newEmployee("出力 三郎");
		assign(e, DAY, "通常");
		attendanceService.approve(punch(e, DAY).getId(), admin(), CLIENT);
		// 同じ月の他のテストの承認待ちが残っていると出力できないので、整形だけを直接確認する
		byte[] bytes = MonthlyReportService.toCsv(reportService.summary(MONTH), CsvProfile.STANDARD);
		String text = new String(bytes, StandardCharsets.UTF_8);
		assertThat(text).startsWith("﻿社員ID,氏名,集計開始日,集計終了日,出勤日数,総労働時間(分),法定内残業(分),時間外労働(分),深夜労働(分),有給日数,欠勤日数\r\n");
		assertThat(text).contains(e.getEmployeeCode() + ",出力 三郎,2031-03-01,2031-03-31,1,480,0,0,0,0,0\r\n");
	}

	@Test
	@DisplayName("CSVの値は、カンマや引用符を囲み、式になる先頭文字を無害化する")
	void csvEscaping() {
		assertThat(MonthlyReportService.cell("山田,太郎")).isEqualTo("\"山田,太郎\"");
		assertThat(MonthlyReportService.cell("a\"b")).isEqualTo("\"a\"\"b\"");
		assertThat(MonthlyReportService.cell("=1+1")).isEqualTo("'=1+1");
		assertThat(MonthlyReportService.cell("A001")).isEqualTo("A001");
	}

	@Test
	@DisplayName("締めると日報の承認・差戻し・承認取消・打刻ができない。取消すと戻る。履歴は消えず、締め直すと行が増える")
	void closeAndReopen() {
		YearMonth month = YearMonth.of(2031, 5);
		LocalDate day = LocalDate.of(2031, 5, 6);
		Employee e = newEmployee("締め 四郎");
		assign(e, day, "通常");
		DailyAttendance a = punch(e, day);

		closingService.close(month, admin(), CLIENT);
		assertThat(closingService.isClosed(month)).isTrue();
		assertThatThrownBy(() -> attendanceService.approve(a.getId(), admin(), CLIENT))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("締め済み");
		assertThatThrownBy(() -> attendanceService.reject(a.getId(), "理由", admin(), CLIENT))
				.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> closingService.close(month, admin(), CLIENT))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("既に");
		at(LocalDate.of(2031, 5, 7), 8, 0);
		assertThatThrownBy(() -> clockService.clockIn(e.getId(), CLIENT))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("締め済み");

		assertThatThrownBy(() -> closingService.reopen(month, "  ", admin(), CLIENT))
				.isInstanceOf(IllegalArgumentException.class);
		closingService.reopen(month, "打刻の修正が必要", admin(), CLIENT);
		assertThat(closingService.isClosed(month)).isFalse();
		attendanceService.approve(a.getId(), admin(), CLIENT);

		closingService.close(month, admin(), CLIENT);
		var history = closingService.history(month);
		assertThat(history).hasSize(2);
		assertThat(history.get(1).closing().getReopenReason()).isEqualTo("打刻の修正が必要");
		assertThat(history.get(1).closing().getReopenedBy()).isEqualTo(admin().getId());
		assertThat(closingRepository.findByTargetMonthOrderByIdDesc(month.toString())).hasSize(2);
		assertThat(audits(AuditAction.MONTHLY_CLOSE)).isGreaterThanOrEqualTo(2);
		assertThat(audits(AuditAction.MONTHLY_REOPEN)).isGreaterThanOrEqualTo(1);
	}

	@Test
	@DisplayName("締めた月は、日報の詳細と一覧に承認などの操作を表示しない")
	void closedMonthHidesButtons() throws Exception {
		YearMonth month = YearMonth.of(2031, 9);
		LocalDate day = LocalDate.of(2031, 9, 2);
		Employee e = newEmployee("非表示 六郎");
		assign(e, day, "通常");
		DailyAttendance a = punch(e, day);
		LoginUser adminUser = login(admin());
		String approveUrl = "/admin/approvals/" + a.getId() + "/approve";

		mockMvc.perform(get("/admin/approvals/" + a.getId()).with(user(adminUser)))
				.andExpect(content().string(containsString(approveUrl)));
		closingService.close(month, admin(), CLIENT);
		mockMvc.perform(get("/admin/approvals/" + a.getId()).with(user(adminUser)))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("締め済み")))
				.andExpect(content().string(not(containsString(approveUrl))));
		mockMvc.perform(get("/admin/approvals").param("month", month.toString()).with(user(adminUser)))
				.andExpect(content().string(containsString("締め済み")))
				.andExpect(content().string(not(containsString("選んだ日報を一括承認"))));
		mockMvc.perform(get("/attendances/" + a.getId()).with(user(login(e))))
				.andExpect(status().isOk()).andExpect(content().string(containsString("締め済み")));
	}

	@Test
	@DisplayName("画面: 管理者は開ける・STAFFは403。CSVは未承認が無い月で出力でき、監査ログに残る")
	void screens() throws Exception {
		LoginUser adminUser = login(admin());
		mockMvc.perform(get("/admin/reports").param("month", "2031-07").with(user(adminUser)))
				.andExpect(status().isOk()).andExpect(content().string(containsString("月次集計")));
		Employee staff = newEmployee("画面 五郎");
		mockMvc.perform(get("/admin/reports").with(user(login(staff)))).andExpect(status().isForbidden());

		long before = audits(AuditAction.CSV_EXPORT);
		mockMvc.perform(get("/admin/reports/csv").param("month", "2031-07").with(user(adminUser)))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith("text/csv"));
		assertThat(audits(AuditAction.CSV_EXPORT)).isEqualTo(before + 1);

		mockMvc.perform(post("/admin/reports/close").param("month", "2031-07").with(csrf()).with(user(adminUser)))
				.andExpect(status().is3xxRedirection());
		assertThat(closingService.isClosed(YearMonth.of(2031, 7))).isTrue();
		mockMvc.perform(get("/attendances").param("month", "2031-07").with(user(login(staff))))
				.andExpect(status().isOk()).andExpect(content().string(containsString("この月の集計")));
	}
}
