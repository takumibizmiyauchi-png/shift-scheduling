package shift.scheduling.shift_scheduling.leave;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import shift.scheduling.shift_scheduling.attendance.AttendanceStatus;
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
import shift.scheduling.shift_scheduling.event.Event;
import shift.scheduling.shift_scheduling.event.EventForm;
import shift.scheduling.shift_scheduling.event.EventService;
import shift.scheduling.shift_scheduling.report.MonthlyClosingService;
import shift.scheduling.shift_scheduling.report.MonthlyReportService;
import shift.scheduling.shift_scheduling.shift.ShiftRepository;
import shift.scheduling.shift_scheduling.shift.ShiftService;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeService;
import shift.scheduling.shift_scheduling.support.MutableClock;
import shift.scheduling.shift_scheduling.support.TestClockConfig;
import shift.scheduling.shift_scheduling.timerecord.ClockService;
import shift.scheduling.shift_scheduling.timerecord.ClockState;

/** 手順8(打刻修正・有給申請・スケジュール)のテスト。2032年の日付と専用の従業員を使う。 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class Step8Test {

	private static final AtomicInteger SEQ = new AtomicInteger();
	private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "test");
	private static final LocalDate DAY = LocalDate.of(2032, 3, 2);

	@Autowired private MockMvc mockMvc;
	@Autowired private MutableClock clock;
	@Autowired private ClockService clockService;
	@Autowired private AttendanceService attendanceService;
	@Autowired private DailyAttendanceRepository repository;
	@Autowired private LeaveService leaveService;
	@Autowired private EventService eventService;
	@Autowired private EmployeeService employeeService;
	@Autowired private EmployeeRepository employeeRepository;
	@Autowired private ShiftService shiftService;
	@Autowired private ShiftRepository shiftRepository;
	@Autowired private ShiftTypeService shiftTypeService;
	@Autowired private MonthlyClosingService closingService;
	@Autowired private MonthlyReportService reportService;
	@Autowired private AuditLogRepository auditLogRepository;

	@BeforeEach
	void resetClock() {
		at(DAY, 9, 0);
	}

	private void at(LocalDate d, int h, int m) {
		clock.setInstant(LocalDateTime.of(d, LocalTime.of(h, m)).atZone(TimeConfig.ZONE).toInstant());
	}

	private Employee newEmployee(Role role) {
		EmployeeForm f = new EmployeeForm();
		f.setEmployeeCode("S" + SEQ.incrementAndGet() + "-" + (System.nanoTime() % 100000));
		f.setName("手順 八郎");
		f.setRole(role);
		f.setHireDate(LocalDate.of(2026, 4, 1));
		f.setPassword("password123");
		return employeeService.create(f);
	}

	private Employee admin() {
		return employeeRepository.findByEmployeeCode("A001").orElseThrow();
	}

	private static LoginUser login(Employee e) {
		return new LoginUser(e.getId(), e.getEmployeeCode(), e.getName(), "x", e.getRole(), true, false);
	}

	private void assign(Employee e, LocalDate date, String typeName) {
		Long id = shiftTypeService.findAll().stream().filter(t -> t.getName().equals(typeName)).findFirst().orElseThrow().getId();
		shiftService.change(e.getId(), date, id, admin(), CLIENT);
	}

	private long audits(AuditAction action) {
		return auditLogRepository.findByAttemptedEmployeeCodeOrderByIdAsc("A001").stream()
				.filter(l -> l.getAction() == action).count();
	}

	// ---- 打刻修正 ----

	@Test
	@DisplayName("退勤の打刻漏れに退勤を足すと、承認待ちになり、履歴が残り、出勤済みのままにならない")
	void editMissingClockOut() {
		Employee e = newEmployee(Role.STAFF);
		assign(e, DAY, "通常");
		at(DAY, 8, 0);
		clockService.clockIn(e.getId(), CLIENT);
		at(DAY.plusDays(2), 9, 0);
		assertThat(clockService.status(e.getId()).state()).isEqualTo(ClockState.CLOCKED_IN);
		DailyAttendance a = repository.findByEmployeeIdAndWorkDate(e.getId(), DAY).orElseThrow();

		attendanceService.editTimes(a.getId(), DAY.atTime(8, 0), DAY.atTime(17, 0), "退勤を押し忘れた", admin(), CLIENT);

		DailyAttendance after = repository.findById(a.getId()).orElseThrow();
		assertThat(after.getStatus()).isEqualTo(AttendanceStatus.PENDING);
		assertThat(after.getWorkMinutes()).isEqualTo(480);
		assertThat(attendanceService.edits(a.getId())).hasSize(1);
		assertThat(attendanceService.edits(a.getId()).get(0).getBeforeAt()).isNull();
		assertThat(clockService.status(e.getId()).state()).isEqualTo(ClockState.NOT_CLOCKED_IN);
		assertThat(audits(AuditAction.TIME_RECORD_EDIT)).isGreaterThanOrEqualTo(1);
	}

	@Test
	@DisplayName("時刻を直すと再計算され、承認済みは承認取消が先に必要。理由なし・退勤が出勤以前・変更なしは拒否")
	void editRules() {
		Employee e = newEmployee(Role.STAFF);
		assign(e, DAY, "通常");
		at(DAY, 8, 0);
		clockService.clockIn(e.getId(), CLIENT);
		at(DAY, 16, 0);
		clockService.clockOut(e.getId(), CLIENT);
		DailyAttendance a = repository.findByEmployeeIdAndWorkDate(e.getId(), DAY).orElseThrow();
		Long id = a.getId();

		assertThatThrownBy(() -> attendanceService.editTimes(id, DAY.atTime(8, 0), DAY.atTime(17, 0), " ", admin(), CLIENT))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> attendanceService.editTimes(id, DAY.atTime(8, 0), DAY.atTime(8, 0), "x", admin(), CLIENT))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> attendanceService.editTimes(id, a.getClockInAt(), a.getClockOutAt(), "x", admin(), CLIENT))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("変更されていません");

		attendanceService.approve(id, admin(), CLIENT);
		assertThatThrownBy(() -> attendanceService.editTimes(id, DAY.atTime(8, 0), DAY.atTime(17, 0), "x", admin(), CLIENT))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("承認取消");
		attendanceService.cancelApproval(id, admin(), CLIENT);
		attendanceService.editTimes(id, DAY.atTime(8, 0), DAY.atTime(17, 0), "退勤時刻の訂正", admin(), CLIENT);
		DailyAttendance after = repository.findById(id).orElseThrow();
		assertThat(after.getWorkMinutes()).isEqualTo(480);
		assertThat(after.getStatus()).isEqualTo(AttendanceStatus.PENDING);
		assertThat(attendanceService.edits(id)).hasSize(1);
	}

	// ---- 有給 ----

	@Test
	@DisplayName("有給の承認で、シフトが有給になり、承認済みの日報ができる。出勤日数には数えず、有給日数に数える。出勤登録はできない")
	void leaveApproval() {
		Employee e = newEmployee(Role.STAFF);
		LocalDate d1 = LocalDate.of(2032, 4, 5);
		LeaveRequest r = leaveService.apply(e.getId(), d1, d1.plusDays(1), LeaveType.FULL, "旅行");
		assertThat(leaveService.pendingCount()).isGreaterThanOrEqualTo(1);

		leaveService.approve(r.getId(), admin(), CLIENT);

		assertThat(shiftRepository.findByEmployeeIdAndWorkDate(e.getId(), d1)).isPresent();
		DailyAttendance a = repository.findByEmployeeIdAndWorkDate(e.getId(), d1).orElseThrow();
		assertThat(a.getStatus()).isEqualTo(AttendanceStatus.APPROVED);
		assertThat(a.isPaidLeave()).isTrue();
		var row = reportService.summary(YearMonth.of(2032, 4)).rows().stream()
				.filter(x -> x.employeeId().equals(e.getId())).findFirst().orElseThrow();
		assertThat(row.workDays()).isZero();
		assertThat(row.paidLeaveDays()).isEqualTo(2);

		at(d1, 8, 0);
		assertThatThrownBy(() -> clockService.clockIn(e.getId(), CLIENT))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("有給");
		assertThatThrownBy(() -> leaveService.approve(r.getId(), admin(), CLIENT))
				.isInstanceOf(IllegalStateException.class);
		assertThat(audits(AuditAction.LEAVE_APPROVE)).isGreaterThanOrEqualTo(1);
	}

	@Test
	@DisplayName("有給の申請の検査: 午前・午後は1日だけ、終了日が先は不可、重複は不可。却下は理由が必須")
	void leaveRules() {
		Employee e = newEmployee(Role.STAFF);
		LocalDate d = LocalDate.of(2032, 6, 7);
		assertThatThrownBy(() -> leaveService.apply(e.getId(), d, d.plusDays(1), LeaveType.AM, null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> leaveService.apply(e.getId(), d, d.minusDays(1), LeaveType.FULL, null))
				.isInstanceOf(IllegalArgumentException.class);
		LeaveRequest r = leaveService.apply(e.getId(), d, d, LeaveType.AM, null);
		assertThatThrownBy(() -> leaveService.apply(e.getId(), d, d, LeaveType.PM, null))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("既に");
		assertThatThrownBy(() -> leaveService.reject(r.getId(), "", admin(), CLIENT))
				.isInstanceOf(IllegalArgumentException.class);
		leaveService.reject(r.getId(), "繁忙期のため", admin(), CLIENT);
		assertThat(leaveService.mine(e.getId()).get(0).request().getStatus()).isEqualTo(LeaveStatus.REJECTED);
		assertThat(shiftRepository.findByEmployeeIdAndWorkDate(e.getId(), d)).isEmpty();
	}

	@Test
	@DisplayName("その日に日報があるときと、締め済みの月は、有給を承認できない")
	void leaveBlocked() {
		Employee e = newEmployee(Role.STAFF);
		LocalDate d = LocalDate.of(2032, 8, 3);
		at(d, 8, 0);
		clockService.clockIn(e.getId(), CLIENT);
		at(d, 17, 0);
		clockService.clockOut(e.getId(), CLIENT);
		LeaveRequest r = leaveService.apply(e.getId(), d, d, LeaveType.FULL, null);
		assertThatThrownBy(() -> leaveService.approve(r.getId(), admin(), CLIENT))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("日報");

		LocalDate d2 = LocalDate.of(2032, 9, 6);
		LeaveRequest r2 = leaveService.apply(e.getId(), d2, d2, LeaveType.FULL, null);
		closingService.close(YearMonth.of(2032, 9), admin(), CLIENT);
		assertThatThrownBy(() -> leaveService.approve(r2.getId(), admin(), CLIENT))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("締め済み");
	}

	// ---- スケジュール ----

	@Test
	@DisplayName("スケジュール: 本人のみの予定は他人に見えない。管理者は他の人の分を登録でき、登録者は見られる。STAFFは他人の予定を変更できない")
	void events() {
		Employee a = newEmployee(Role.STAFF);
		Employee b = newEmployee(Role.STAFF);
		YearMonth month = YearMonth.of(2032, 10);
		Event mine = eventService.create(form("私用", "2032-10-05T10:00", "2032-10-05T11:00", "PRIVATE", null), a);
		Event pub = eventService.create(form("全体会議", "2032-10-06T10:00", "2032-10-06T11:00", "PUBLIC", null), a);

		assertThat(eventService.month(month, b)).extracting(v -> v.event().getTitle()).contains("全体会議").doesNotContain("私用");
		assertThat(eventService.month(month, a)).extracting(v -> v.event().getTitle()).contains("私用", "全体会議");
		assertThatThrownBy(() -> eventService.get(mine.getId(), b)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> eventService.update(pub.getId(), form("乗っ取り", "2032-10-06T10:00", "2032-10-06T11:00", "PUBLIC", null), b))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> eventService.delete(pub.getId(), b)).isInstanceOf(IllegalArgumentException.class);

		Event proxy = eventService.create(form("代理登録", "2032-10-07T10:00", "2032-10-07T11:00", "PRIVATE", b.getId()), admin());
		assertThat(proxy.getEmployeeId()).isEqualTo(b.getId());
		assertThat(eventService.month(month, b)).extracting(v -> v.event().getTitle()).contains("代理登録");
		// STAFFが持ち主を他人に指定しても、自分の予定になる
		Event self = eventService.create(form("なりすまし", "2032-10-08T10:00", "2032-10-08T11:00", "PUBLIC", b.getId()), a);
		assertThat(self.getEmployeeId()).isEqualTo(a.getId());

		eventService.update(mine.getId(), form("私用(変更)", "2032-10-05T10:00", "2032-10-05T12:00", "PRIVATE", null), a);
		eventService.delete(pub.getId(), a);
		assertThat(eventService.month(month, a)).extracting(v -> v.event().getTitle()).contains("私用(変更)").doesNotContain("全体会議");
	}

	@Test
	@DisplayName("スケジュールの入力検査: タイトル必須、終了は開始より後")
	void eventValidation() {
		Employee a = newEmployee(Role.STAFF);
		assertThatThrownBy(() -> eventService.create(form(" ", "2032-10-05T10:00", "2032-10-05T11:00", "PUBLIC", null), a))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> eventService.create(form("x", "2032-10-05T11:00", "2032-10-05T10:00", "PUBLIC", null), a))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> eventService.create(form("x", "bad", "bad", "PUBLIC", null), a))
				.isInstanceOf(IllegalArgumentException.class);
	}

	private static EventForm form(String title, String start, String end, String vis, Long owner) {
		EventForm f = new EventForm();
		f.setTitle(title);
		f.setStartAt(start);
		f.setEndAt(end);
		f.setVisibility(vis);
		f.setEmployeeId(owner);
		return f;
	}

	@Test
	@DisplayName("スケジュールのカレンダー: 予定を表示し、自分のシフトは確定した月だけ表示する")
	void eventCalendar() throws Exception {
		Employee e = newEmployee(Role.STAFF);
		YearMonth month = YearMonth.of(2033, 2);
		assign(e, month.atDay(8), "遅番");
		eventService.create(form("歓迎会", "2033-02-10T18:00", "2033-02-10T20:00", "PRIVATE", null), e);

		mockMvc.perform(get("/events").param("month", "2033-02").with(user(login(e)))).andExpect(status().isOk())
				.andExpect(content().string(containsString("18:00 歓迎会")))
				.andExpect(content().string(org.hamcrest.Matchers.not(containsString("シフト: 遅番"))));

		shiftService.confirm(month, admin(), CLIENT);
		mockMvc.perform(get("/events").param("month", "2033-02").with(user(login(e)))).andExpect(status().isOk())
				.andExpect(content().string(containsString("シフト: 遅番")));
		mockMvc.perform(get("/events/new").param("date", "2033-02-10").with(user(login(e))))
				.andExpect(content().string(containsString("2033-02-10T09:00")));
	}

	// ---- 画面 ----

	@Test
	@DisplayName("画面: 有給・スケジュール・打刻修正が描画され、STAFFは管理者の画面を開けない")
	void screens() throws Exception {
		Employee staff = newEmployee(Role.STAFF);
		LoginUser st = login(staff);
		LoginUser ad = login(admin());
		mockMvc.perform(get("/leaves").with(user(st))).andExpect(status().isOk()).andExpect(content().string(containsString("有給申請")));
		mockMvc.perform(get("/leaves/new").with(user(st))).andExpect(status().isOk());
		mockMvc.perform(post("/leaves").param("leaveType", "FULL").param("startDate", "2032-11-01").with(csrf()).with(user(st)))
				.andExpect(status().is3xxRedirection());
		mockMvc.perform(get("/admin/leaves").with(user(ad))).andExpect(status().isOk());
		mockMvc.perform(get("/admin/leaves").with(user(st))).andExpect(status().isForbidden());
		mockMvc.perform(get("/events").param("month", "2032-11").with(user(st))).andExpect(status().isOk());
		mockMvc.perform(get("/events/new").with(user(st))).andExpect(status().isOk());
		mockMvc.perform(get("/events/new").with(user(ad))).andExpect(status().isOk()).andExpect(content().string(containsString("持ち主")));

		at(DAY.plusDays(40), 8, 0);
		LocalDate d = DAY.plusDays(40);
		clockService.clockIn(staff.getId(), CLIENT);
		at(d, 17, 0);
		clockService.clockOut(staff.getId(), CLIENT);
		Long id = repository.findByEmployeeIdAndWorkDate(staff.getId(), d).orElseThrow().getId();
		mockMvc.perform(get("/admin/approvals/" + id + "/edit").with(user(ad))).andExpect(status().isOk())
				.andExpect(content().string(containsString("打刻の修正")));
		mockMvc.perform(get("/admin/approvals/" + id + "/edit").with(user(st))).andExpect(status().isForbidden());
		mockMvc.perform(post("/admin/approvals/" + id + "/edit").param("clockIn", d + "T08:00").param("clockOut", d + "T18:00")
				.param("reason", "訂正").with(csrf()).with(user(ad))).andExpect(status().is3xxRedirection());
		assertThat(repository.findById(id).orElseThrow().getWorkMinutes()).isGreaterThan(0);
		mockMvc.perform(get("/admin/approvals/" + id).with(user(ad))).andExpect(content().string(containsString("打刻修正の履歴")));
	}
}
