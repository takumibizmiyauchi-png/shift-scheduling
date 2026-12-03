package shift.scheduling.shift_scheduling.shift;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import shift.scheduling.shift_scheduling.audit.AuditAction;
import shift.scheduling.shift_scheduling.audit.AuditLogRepository;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeForm;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.employee.EmployeeService;
import shift.scheduling.shift_scheduling.employee.Role;
import shift.scheduling.shift_scheduling.shifttype.ShiftType;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeService;

@SpringBootTest
@AutoConfigureMockMvc
class ShiftServiceTest {

	private static final AtomicInteger SEQ = new AtomicInteger();
	private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "test");
	private static final YearMonth MONTH = YearMonth.of(2030, 3);

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private ShiftService shiftService;
	@Autowired
	private ShiftRepository shiftRepository;
	@Autowired
	private ShiftConfirmationRepository confirmationRepository;
	@Autowired
	private ShiftTypeService shiftTypeService;
	@Autowired
	private EmployeeService employeeService;
	@Autowired
	private EmployeeRepository employeeRepository;
	@Autowired
	private AuditLogRepository auditLogRepository;

	private long auditCount(AuditAction action) {
		return auditLogRepository.findByAttemptedEmployeeCodeOrderByIdAsc("A001").stream()
				.filter(l -> l.getAction() == action).count();
	}

	private Employee actor() {
		return employeeRepository.findByEmployeeCode("A001").orElseThrow();
	}

	private Employee newEmployee(LocalDate hire, LocalDate retire) {
		EmployeeForm f = new EmployeeForm();
		f.setEmployeeCode("SH" + SEQ.incrementAndGet() + "-" + (System.nanoTime() % 100000));
		f.setName("シフト太郎");
		f.setHireDate(hire);
		f.setRetireDate(retire);
		f.setPassword("password123");
		return employeeService.create(f);
	}

	private ShiftType type(String name) {
		return shiftTypeService.findAll().stream().filter(t -> t.getName().equals(name)).findFirst().orElseThrow();
	}

	@Test
	@DisplayName("セルの追加・更新・クリアができ、1人1日1件のまま、監査ログに残る")
	void changeCell() {
		Employee e = newEmployee(LocalDate.of(2026, 4, 1), null);
		LocalDate day = LocalDate.of(2030, 3, 5);
		long auditBefore = auditCount(AuditAction.SHIFT_UPDATE);

		shiftService.change(e.getId(), day, type("通常").getId(), actor(), CLIENT);
		shiftService.change(e.getId(), day, type("休日").getId(), actor(), CLIENT);
		assertThat(shiftRepository.findByEmployeeIdAndWorkDate(e.getId(), day).orElseThrow().getShiftTypeId())
				.isEqualTo(type("休日").getId());

		shiftService.change(e.getId(), day, null, actor(), CLIENT);
		assertThat(shiftRepository.findByEmployeeIdAndWorkDate(e.getId(), day)).isEmpty();

		assertThat(auditCount(AuditAction.SHIFT_UPDATE)).isEqualTo(auditBefore + 3);
		assertThat(auditLogRepository.findByAttemptedEmployeeCodeOrderByIdAsc("A001")).anyMatch(l -> l.getAction() == AuditAction.SHIFT_UPDATE
				&& l.getDetail() != null && l.getDetail().contains("通常 → 休日"));
	}

	@Test
	@DisplayName("在籍期間外の日と、無効な勤務形態は拒否される")
	void rejectInvalid() {
		Employee e = newEmployee(LocalDate.of(2030, 3, 10), LocalDate.of(2030, 3, 20));
		Long normal = type("通常").getId();
		assertThatThrownBy(() -> shiftService.change(e.getId(), LocalDate.of(2030, 3, 9), normal, actor(), CLIENT))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> shiftService.change(e.getId(), LocalDate.of(2030, 3, 21), normal, actor(), CLIENT))
				.isInstanceOf(IllegalArgumentException.class);
		shiftService.change(e.getId(), LocalDate.of(2030, 3, 10), normal, actor(), CLIENT);
		shiftService.change(e.getId(), LocalDate.of(2030, 3, 20), normal, actor(), CLIENT);

		ShiftType t = shiftTypeService.create(inactiveForm());
		shiftTypeService.changeActive(t.getId(), false);
		assertThatThrownBy(() -> shiftService.change(e.getId(), LocalDate.of(2030, 3, 12), t.getId(), actor(), CLIENT))
				.isInstanceOf(IllegalArgumentException.class);
	}

	private static shift.scheduling.shift_scheduling.shifttype.ShiftTypeForm inactiveForm() {
		var f = new shift.scheduling.shift_scheduling.shifttype.ShiftTypeForm();
		f.setName("停止予定");
		f.setCategory(shift.scheduling.shift_scheduling.shifttype.ShiftCategory.DAY_OFF);
		return f;
	}

	@Test
	@DisplayName("確定すると警告が記録され、確定後の変更で「再確定が必要」になり、再確定で戻る")
	void confirmAndModify() {
		Employee e = newEmployee(LocalDate.of(2026, 4, 1), null);
		YearMonth month = YearMonth.of(2030, 6);

		List<HolidayChecker.Warning> warnings = shiftService.confirm(month, actor(), CLIENT);
		assertThat(warnings).anyMatch(w -> w.employeeId().equals(e.getId()));
		ShiftConfirmation c = confirmationRepository.findById("2030-06").orElseThrow();
		assertThat(c.isModifiedAfter()).isFalse();
		assertThat(c.getHolidayWarnings()).contains(e.getName());

		boolean need = shiftService.change(e.getId(), LocalDate.of(2030, 6, 5), type("通常").getId(), actor(), CLIENT);
		assertThat(need).isTrue();
		assertThat(confirmationRepository.findById("2030-06").orElseThrow().isModifiedAfter()).isTrue();
		assertThat(shiftService.status(month).modifiedAfter()).isTrue();

		shiftService.confirm(month, actor(), CLIENT);
		assertThat(shiftService.status(month).modifiedAfter()).isFalse();
		assertThat(auditCount(AuditAction.SHIFT_CONFIRM)).isPositive();
	}

	@Test
	@DisplayName("未確定の月の変更では再確定の表示にならない")
	void changeBeforeConfirm() {
		Employee e = newEmployee(LocalDate.of(2026, 4, 1), null);
		assertThat(shiftService.change(e.getId(), LocalDate.of(2030, 8, 5), type("通常").getId(), actor(), CLIENT)).isFalse();
		assertThat(shiftService.status(YearMonth.of(2030, 8)).confirmed()).isFalse();
	}

	@Test
	@DisplayName("休日を入れた週は警告から外れる")
	void holidayWarningClears() {
		Employee e = newEmployee(LocalDate.of(2026, 4, 1), null);
		YearMonth month = YearMonth.of(2030, 9);
		long before = shiftService.checkHolidays(month).stream().filter(w -> w.employeeId().equals(e.getId())).count();
		shiftService.change(e.getId(), LocalDate.of(2030, 9, 4), type("休日").getId(), actor(), CLIENT);
		shiftService.change(e.getId(), LocalDate.of(2030, 9, 5), type("有給").getId(), actor(), CLIENT);
		long after = shiftService.checkHolidays(month).stream().filter(w -> w.employeeId().equals(e.getId())).count();
		assertThat(after).isEqualTo(before - 1);
	}

	@Test
	@DisplayName("画面が表示でき、セル保存のAPIが動き、一般従業員は使えない")
	void screenAndApi() throws Exception {
		LoginUser admin = new LoginUser(actor().getId(), "A001", "山田 太郎", "x", Role.ADMIN, true, false);
		LoginUser staff = new LoginUser(2L, "S001", "佐藤 花子", "x", Role.STAFF, true, false);
		Employee e = newEmployee(LocalDate.of(2026, 4, 1), null);

		mockMvc.perform(get("/admin/shifts").param("month", "2030-03").with(user(admin)))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("shift-table")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("シフト太郎")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("tabindex=\"0\"")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("data-csrf-header")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("data-employee=\"" + e.getId() + "\"")));

		mockMvc.perform(post("/admin/shifts/cell").with(user(admin)).with(csrf())
				.param("employeeId", e.getId().toString()).param("date", "2030-03-04")
				.param("shiftTypeId", type("通常").getId().toString()))
				.andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true));
		mockMvc.perform(post("/admin/shifts/cell").with(user(admin)).with(csrf())
				.param("employeeId", e.getId().toString()).param("date", "2020-01-01"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.ok").value(false));
		mockMvc.perform(post("/admin/shifts/cell").with(user(admin))
				.param("employeeId", e.getId().toString()).param("date", "2030-03-04"))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/admin/shifts").with(user(staff))).andExpect(status().isForbidden());
		mockMvc.perform(get("/admin/shifts/check").param("month", "2030-03").with(user(admin)))
				.andExpect(status().isOk()).andExpect(jsonPath("$.warnings").isArray());
	}
}
