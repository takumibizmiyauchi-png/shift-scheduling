package shift.scheduling.shift_scheduling.attendance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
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
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.common.TimeConfig;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeForm;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.employee.EmployeeService;
import shift.scheduling.shift_scheduling.employee.Role;
import shift.scheduling.shift_scheduling.shift.ShiftService;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeForm;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeService;
import shift.scheduling.shift_scheduling.support.MutableClock;
import shift.scheduling.shift_scheduling.support.TestClockConfig;
import shift.scheduling.shift_scheduling.timerecord.ClockService;

/** 打刻 → 日報(勤務時間の計算) → 承認・差戻し・承認取消・再提出 の流れのテスト。 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class AttendanceFlowTest {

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
	private AttendanceService attendanceService;
	@Autowired
	private DailyAttendanceRepository repository;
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
		clock.setInstant(TestClockConfig.BASE_TIME);
	}

	private Employee newEmployee(Role role) {
		EmployeeForm f = new EmployeeForm();
		f.setEmployeeCode("F" + SEQ.incrementAndGet() + "-" + (System.nanoTime() % 100000));
		f.setName("日報 太郎");
		f.setRole(role);
		f.setHireDate(LocalDate.of(2026, 4, 1));
		f.setPassword("password123");
		return employeeService.create(f);
	}

	private Employee admin() {
		return employeeRepository.findByEmployeeCode("A001").orElseThrow();
	}

	private void assign(Employee e, LocalDate date, String typeName) {
		Long id = shiftTypeService.findAll().stream().filter(t -> t.getName().equals(typeName)).findFirst().orElseThrow().getId();
		shiftService.change(e.getId(), date, id, admin(), CLIENT);
	}

	private void at(LocalDate d, int h, int m) {
		clock.setInstant(LocalDateTime.of(d, java.time.LocalTime.of(h, m)).atZone(TimeConfig.ZONE).toInstant());
	}

	/** 出勤〜退勤を打刻して、できた日報を返す。 */
	private DailyAttendance punch(Employee e, LocalDate workDate, int inH, int inM, LocalDate outDate, int outH, int outM) {
		at(workDate, inH, inM);
		clockService.clockIn(e.getId(), CLIENT);
		at(outDate, outH, outM);
		clockService.clockOut(e.getId(), CLIENT);
		return repository.findByEmployeeIdAndWorkDate(e.getId(), workDate).orElseThrow();
	}

	private long audits(AuditAction action) {
		return auditLogRepository.findByAttemptedEmployeeCodeOrderByIdAsc("A001").stream().filter(l -> l.getAction() == action).count();
	}

	@Test
	@DisplayName("出勤で未確定の日報ができ、退勤で勤務時間が計算されて承認待ちになる")
	void draftThenPending() {
		Employee e = newEmployee(Role.STAFF);
		assign(e, DAY, "通常");
		at(DAY, 8, 0);
		clockService.clockIn(e.getId(), CLIENT);
		DailyAttendance draft = repository.findByEmployeeIdAndWorkDate(e.getId(), DAY).orElseThrow();
		assertThat(draft.getStatus()).isEqualTo(AttendanceStatus.DRAFT);
		assertThat(draft.getWorkMinutes()).isNull();

		at(DAY, 17, 0);
		clockService.clockOut(e.getId(), CLIENT);
		DailyAttendance a = repository.findByEmployeeIdAndWorkDate(e.getId(), DAY).orElseThrow();
		assertThat(a.getStatus()).isEqualTo(AttendanceStatus.PENDING);
		assertThat(a.getWorkMinutes()).isEqualTo(480);
		assertThat(a.getSnapshotShiftName()).isEqualTo("通常");
		assertThat(a.getSnapshotBreakMinutes()).isEqualTo(60);
		assertThat(a.isUnscheduled()).isFalse();
		assertThat(a.warningList()).isEmpty();
	}

	@Test
	@DisplayName("勤務形態を後から編集しても、確定済みの日報の予定・休憩は変わらない")
	void snapshotIsKept() {
		Employee e = newEmployee(Role.STAFF);
		ShiftTypeForm f = new ShiftTypeForm();
		f.setName("一時");
		f.setCategory(shift.scheduling.shift_scheduling.shifttype.ShiftCategory.WORK);
		f.setStartTime(java.time.LocalTime.of(8, 0));
		f.setEndTime(java.time.LocalTime.of(17, 0));
		f.setBreakMinutes(60);
		f.setColor("#123456");
		var type = shiftTypeService.create(f);
		shiftService.change(e.getId(), DAY, type.getId(), admin(), CLIENT);

		DailyAttendance a = punch(e, DAY, 8, 0, DAY, 17, 0);
		f.setStartTime(java.time.LocalTime.of(10, 0));
		f.setBreakMinutes(15);
		shiftTypeService.update(type.getId(), f);

		DailyAttendance again = repository.findById(a.getId()).orElseThrow();
		assertThat(again.getSnapshotStartTime()).isEqualTo(java.time.LocalTime.of(8, 0));
		assertThat(again.getSnapshotBreakMinutes()).isEqualTo(60);
		assertThat(again.getWorkMinutes()).isEqualTo(480);
	}

	@Test
	@DisplayName("夜勤は勤務開始日の日報になり、深夜7時間・勤務8時間")
	void nightShiftReport() {
		Employee e = newEmployee(Role.STAFF);
		assign(e, DAY, "夜勤");
		DailyAttendance a = punch(e, DAY, 20, 0, DAY.plusDays(1), 5, 0);
		assertThat(a.getWorkDate()).isEqualTo(DAY);
		assertThat(a.getWorkMinutes()).isEqualTo(480);
		assertThat(a.getLateNightMinutes()).isEqualTo(420);
		assertThat(a.getClockOutAt()).isEqualTo(LocalDateTime.of(2026, 12, 2, 5, 0));
	}

	@Test
	@DisplayName("警告: 予定外出勤、予定との差(30分以上)、休憩の不足")
	void warnings() {
		Employee unplanned = newEmployee(Role.STAFF);
		DailyAttendance a = punch(unplanned, DAY, 9, 0, DAY, 18, 0);
		assertThat(a.warningList()).contains(AttendanceWarning.UNSCHEDULED, AttendanceWarning.BREAK_SHORT);
		assertThat(a.isUnscheduled()).isTrue();

		Employee late = newEmployee(Role.STAFF);
		assign(late, DAY, "通常");
		DailyAttendance b = punch(late, DAY, 8, 30, DAY, 17, 0);
		assertThat(b.warningList()).containsExactly(AttendanceWarning.SCHEDULE_DIFF);

		Employee ok = newEmployee(Role.STAFF);
		assign(ok, DAY, "通常");
		assertThat(punch(ok, DAY, 8, 29, DAY, 17, 0).warningList()).isEmpty();
	}

	@Test
	@DisplayName("退勤が無いまま翌日正午を過ぎた未確定の日報には「退勤の打刻漏れ」が付く")
	void missingClockOut() {
		Employee e = newEmployee(Role.STAFF);
		at(DAY, 8, 0);
		clockService.clockIn(e.getId(), CLIENT);
		at(DAY.plusDays(1), 11, 0);
		assertThat(attendanceService.findMine(e.getId(), YearMonth.of(2026, 12)).get(0).warnings()).isEmpty();
		at(DAY.plusDays(1), 12, 1);
		assertThat(attendanceService.findMine(e.getId(), YearMonth.of(2026, 12)).get(0).warnings())
				.containsExactly(AttendanceWarning.MISSING_CLOCK_OUT);
	}

	@Test
	@DisplayName("承認 → 承認取消 → 再承認ができ、監査ログに残る。承認待ち以外は承認できない")
	void approveAndCancel() {
		Employee e = newEmployee(Role.STAFF);
		assign(e, DAY, "通常");
		DailyAttendance a = punch(e, DAY, 8, 0, DAY, 17, 0);
		long approveBefore = audits(AuditAction.APPROVE);
		long cancelBefore = audits(AuditAction.CANCEL_APPROVAL);

		attendanceService.approve(a.getId(), admin(), CLIENT);
		DailyAttendance approved = repository.findById(a.getId()).orElseThrow();
		assertThat(approved.getStatus()).isEqualTo(AttendanceStatus.APPROVED);
		assertThat(approved.getApprovedBy()).isEqualTo(admin().getId());
		assertThat(approved.getApprovedAt()).isNotNull();
		assertThatThrownBy(() -> attendanceService.approve(a.getId(), admin(), CLIENT)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> attendanceService.reject(a.getId(), "理由", admin(), CLIENT)).isInstanceOf(IllegalStateException.class);

		attendanceService.cancelApproval(a.getId(), admin(), CLIENT);
		DailyAttendance back = repository.findById(a.getId()).orElseThrow();
		assertThat(back.getStatus()).isEqualTo(AttendanceStatus.PENDING);
		assertThat(back.getApprovedBy()).isNull();
		attendanceService.approve(a.getId(), admin(), CLIENT);

		assertThat(audits(AuditAction.APPROVE)).isEqualTo(approveBefore + 2);
		assertThat(audits(AuditAction.CANCEL_APPROVAL)).isEqualTo(cancelBefore + 1);
	}

	@Test
	@DisplayName("未確定の日報は承認できない")
	void cannotApproveDraft() {
		Employee e = newEmployee(Role.STAFF);
		at(DAY, 8, 0);
		clockService.clockIn(e.getId(), CLIENT);
		Long id = repository.findByEmployeeIdAndWorkDate(e.getId(), DAY).orElseThrow().getId();
		assertThatThrownBy(() -> attendanceService.approve(id, admin(), CLIENT)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("差戻しは理由が必須。本人がコメントを付けて再提出でき、他人は再提出できない")
	void rejectAndResubmit() {
		Employee e = newEmployee(Role.STAFF);
		Employee other = newEmployee(Role.STAFF);
		assign(e, DAY, "通常");
		DailyAttendance a = punch(e, DAY, 8, 0, DAY, 17, 0);

		assertThatThrownBy(() -> attendanceService.reject(a.getId(), "  ", admin(), CLIENT)).isInstanceOf(IllegalArgumentException.class);
		attendanceService.reject(a.getId(), "退勤時刻が違います", admin(), CLIENT);
		DailyAttendance rejected = repository.findById(a.getId()).orElseThrow();
		assertThat(rejected.getStatus()).isEqualTo(AttendanceStatus.REJECTED);
		assertThat(rejected.getRejectReason()).isEqualTo("退勤時刻が違います");
		assertThat(attendanceService.rejectedCount(e.getId())).isEqualTo(1);

		assertThatThrownBy(() -> attendanceService.resubmit(a.getId(), e.getId(), "")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> attendanceService.resubmit(a.getId(), other.getId(), "私です")).isInstanceOf(IllegalArgumentException.class);
		attendanceService.resubmit(a.getId(), e.getId(), "17時で正しいです");
		DailyAttendance again = repository.findById(a.getId()).orElseThrow();
		assertThat(again.getStatus()).isEqualTo(AttendanceStatus.PENDING);
		assertThat(again.getResubmitComment()).isEqualTo("17時で正しいです");
		assertThat(attendanceService.rejectedCount(e.getId())).isZero();
	}

	@Test
	@DisplayName("一括承認は、警告の無い承認待ちだけを承認し、警告のあるものは承認しない")
	void bulkApprove() {
		Employee clean = newEmployee(Role.STAFF);
		assign(clean, DAY, "通常");
		DailyAttendance a1 = punch(clean, DAY, 8, 0, DAY, 17, 0);
		Employee warned = newEmployee(Role.STAFF);
		DailyAttendance a2 = punch(warned, DAY, 9, 0, DAY, 18, 0);
		Employee draft = newEmployee(Role.STAFF);
		at(DAY, 8, 0);
		clockService.clockIn(draft.getId(), CLIENT);
		Long a3 = repository.findByEmployeeIdAndWorkDate(draft.getId(), DAY).orElseThrow().getId();

		AttendanceService.BulkResult r = attendanceService.bulkApprove(List.of(a1.getId(), a2.getId(), a3), admin(), CLIENT);
		assertThat(r.approved()).isEqualTo(1);
		assertThat(r.skipped()).isEqualTo(2);
		assertThat(repository.findById(a1.getId()).orElseThrow().getStatus()).isEqualTo(AttendanceStatus.APPROVED);
		assertThat(repository.findById(a2.getId()).orElseThrow().getStatus()).isEqualTo(AttendanceStatus.PENDING);
		assertThat(repository.findById(a3).orElseThrow().getStatus()).isEqualTo(AttendanceStatus.DRAFT);

		// 警告のある日報は、1件ずつなら承認できる
		attendanceService.approve(a2.getId(), admin(), CLIENT);
		assertThat(repository.findById(a2.getId()).orElseThrow().getStatus()).isEqualTo(AttendanceStatus.APPROVED);
	}

	@Test
	@DisplayName("管理者が複数いるとき、自分の日報は自分で承認できない(他の管理者なら承認できる)")
	void selfApprovalBlocked() {
		Employee selfAdmin = newEmployee(Role.ADMIN);
		assertThat(employeeRepository.countByRoleAndEnabledTrue(Role.ADMIN)).isGreaterThan(1);
		assign(selfAdmin, DAY, "通常");
		DailyAttendance a = punch(selfAdmin, DAY, 8, 0, DAY, 17, 0);

		assertThatThrownBy(() -> attendanceService.approve(a.getId(), selfAdmin, CLIENT))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("他の管理者");
		assertThat(attendanceService.bulkApprove(List.of(a.getId()), selfAdmin, CLIENT).approved()).isZero();
		attendanceService.approve(a.getId(), admin(), CLIENT);
		assertThat(repository.findById(a.getId()).orElseThrow().getStatus()).isEqualTo(AttendanceStatus.APPROVED);
	}

	@Test
	@DisplayName("画面: 管理者の承認操作、本人の閲覧と再提出、他人の日報は404、一般従業員は承認画面に入れない")
	void screens() throws Exception {
		Employee e = newEmployee(Role.STAFF);
		Employee other = newEmployee(Role.STAFF);
		assign(e, DAY, "通常");
		DailyAttendance a = punch(e, DAY, 8, 0, DAY, 17, 0);
		LoginUser adminUser = new LoginUser(admin().getId(), "A001", "山田 太郎", "x", Role.ADMIN, true, false);
		LoginUser staff = new LoginUser(e.getId(), e.getEmployeeCode(), e.getName(), "x", Role.STAFF, true, false);
		LoginUser otherStaff = new LoginUser(other.getId(), other.getEmployeeCode(), other.getName(), "x", Role.STAFF, true, false);

		mockMvc.perform(get("/admin/approvals").param("month", "2026-12").with(user(adminUser)))
				.andExpect(status().isOk()).andExpect(content().string(containsString("日報 太郎")));
		mockMvc.perform(get("/admin/approvals/{id}", a.getId()).with(user(adminUser)))
				.andExpect(status().isOk()).andExpect(content().string(containsString("/approve")));
		mockMvc.perform(get("/admin/approvals").with(user(staff))).andExpect(status().isForbidden());
		mockMvc.perform(post("/admin/approvals/{id}/approve", a.getId()).with(user(adminUser))).andExpect(status().isForbidden());

		// 理由なしの差戻しはエラーで戻り、状態は変わらない
		mockMvc.perform(post("/admin/approvals/{id}/reject", a.getId()).with(user(adminUser)).with(csrf()))
				.andExpect(redirectedUrl("/admin/approvals/" + a.getId()));
		assertThat(repository.findById(a.getId()).orElseThrow().getStatus()).isEqualTo(AttendanceStatus.PENDING);
		mockMvc.perform(post("/admin/approvals/{id}/reject", a.getId()).with(user(adminUser)).with(csrf()).param("reason", "確認してください"))
				.andExpect(redirectedUrl("/admin/approvals/" + a.getId()));
		assertThat(repository.findById(a.getId()).orElseThrow().getStatus()).isEqualTo(AttendanceStatus.REJECTED);

		mockMvc.perform(get("/attendances/{id}", a.getId()).with(user(staff)))
				.andExpect(status().isOk()).andExpect(content().string(containsString("確認してください")))
				.andExpect(content().string(containsString("/resubmit")));
		mockMvc.perform(get("/attendances/{id}", a.getId()).with(user(otherStaff))).andExpect(status().isNotFound());
		mockMvc.perform(post("/attendances/{id}/resubmit", a.getId()).with(user(otherStaff)).with(csrf()).param("comment", "x"))
				.andExpect(status().isNotFound());
		mockMvc.perform(post("/attendances/{id}/resubmit", a.getId()).with(user(staff)).with(csrf()).param("comment", "直しました"))
				.andExpect(redirectedUrl("/attendances/" + a.getId()));
		assertThat(repository.findById(a.getId()).orElseThrow().getStatus()).isEqualTo(AttendanceStatus.PENDING);

		mockMvc.perform(get("/attendances").param("month", "2026-12").with(user(staff))).andExpect(status().isOk());
		mockMvc.perform(get("/home").with(user(adminUser))).andExpect(status().isOk())
				.andExpect(content().string(containsString("承認待ち")));
	}
}
