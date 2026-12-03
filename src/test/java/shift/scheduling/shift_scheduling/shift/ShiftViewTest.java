package shift.scheduling.shift_scheduling.shift;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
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

import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeForm;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.employee.EmployeeService;
import shift.scheduling.shift_scheduling.employee.Role;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeService;

@SpringBootTest
@AutoConfigureMockMvc
class ShiftViewTest {

	private static final AtomicInteger SEQ = new AtomicInteger();

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private ShiftService shiftService;
	@Autowired
	private EmployeeService employeeService;
	@Autowired
	private EmployeeRepository employeeRepository;
	@Autowired
	private ShiftTypeService shiftTypeService;

	private Employee newStaff(String name) {
		EmployeeForm f = new EmployeeForm();
		f.setEmployeeCode("V" + SEQ.incrementAndGet() + "-" + (System.nanoTime() % 100000));
		f.setName(name);
		f.setHireDate(LocalDate.of(2026, 4, 1));
		f.setPassword("password123");
		return employeeService.create(f);
	}

	private static LoginUser login(Employee e) {
		return new LoginUser(e.getId(), e.getEmployeeCode(), e.getName(), "x", Role.STAFF, true, false);
	}

	@Test
	@DisplayName("カレンダーは月曜始まりで、月の前後を空きで埋める(2026年12月は火曜始まり)")
	void calendarLayout() {
		YearMonth ym = YearMonth.of(2026, 12);
		var cells = ym.atDay(1).datesUntil(ym.atEndOfMonth().plusDays(1))
				.map(d -> new ShiftService.Cell(d, true, null, "", "")).toList();
		List<List<ShiftService.Cell>> weeks = ShiftViewController.calendarWeeks(cells, ym);
		assertThat(weeks).hasSize(5);
		assertThat(weeks).allMatch(w -> w.size() == 7);
		assertThat(weeks.get(0).get(0)).isNull();
		assertThat(weeks.get(0).get(1).date()).isEqualTo(LocalDate.of(2026, 12, 1));
		assertThat(weeks.get(4).get(3).date()).isEqualTo(LocalDate.of(2026, 12, 31));
		assertThat(weeks.get(4).get(4)).isNull();
	}

	@Test
	@DisplayName("一般従業員が、自分のシフトと全員のシフトを見られる")
	void staffCanView() throws Exception {
		Employee me = newStaff("閲覧 自分");
		Employee other = newStaff("閲覧 他人");
		Employee admin = employeeRepository.findByEmployeeCode("A001").orElseThrow();
		Long dayOff = shiftTypeService.findAll().stream().filter(t -> t.getName().equals("休日")).findFirst().orElseThrow().getId();
		shiftService.change(me.getId(), LocalDate.of(2031, 5, 6), dayOff, admin, new ClientInfo("127.0.0.1", "t"));

		mockMvc.perform(get("/shifts").param("month", "2031-05").with(user(login(me))))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("calendar")))
				.andExpect(content().string(containsString("休日")))
				.andExpect(content().string(not(containsString("閲覧 他人"))));

		mockMvc.perform(get("/shifts").param("month", "2031-05").param("view", "all").with(user(login(me))))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("閲覧 他人")))
				.andExpect(content().string(containsString("閲覧 自分")))
				.andExpect(content().string(containsString("my-row")));
		assertThat(other.getId()).isNotNull();
	}

	@Test
	@DisplayName("不正な月は当月に戻り、未ログインはログイン画面へ")
	void invalidMonthAndAnonymous() throws Exception {
		Employee me = newStaff("閲覧 三人目");
		mockMvc.perform(get("/shifts").param("month", "abc").with(user(login(me)))).andExpect(status().isOk());
		mockMvc.perform(get("/shifts")).andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));
	}
}
