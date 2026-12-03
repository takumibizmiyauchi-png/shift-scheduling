package shift.scheduling.shift_scheduling.employee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import shift.scheduling.shift_scheduling.auth.LoginUser;

@SpringBootTest
@AutoConfigureMockMvc
class EmployeeManagementTest {

	private static final AtomicInteger SEQ = new AtomicInteger();

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private EmployeeService service;
	@Autowired
	private EmployeeRepository repository;
	@Autowired
	private PasswordEncoder encoder;

	private static LoginUser admin() {
		return new LoginUser(1L, "ADM-T", "管理者", "x", Role.ADMIN, true, false);
	}

	private static String code() {
		return "T" + SEQ.incrementAndGet() + "-" + (System.nanoTime() % 100000);
	}

	@Test
	@DisplayName("登録するとパスワードはハッシュ化され、社員IDの重複は拒否される")
	void createAndDuplicate() throws Exception {
		String code = code();
		mockMvc.perform(post("/admin/employees").with(user(admin())).with(csrf())
				.param("employeeCode", code).param("name", "テスト 太郎").param("role", "STAFF")
				.param("hireDate", "2026-04-01").param("displayOrder", "10").param("password", "password123"))
				.andExpect(status().is3xxRedirection());
		Employee e = repository.findByEmployeeCode(code).orElseThrow();
		assertThat(e.getPasswordHash()).isNotEqualTo("password123");
		assertThat(encoder.matches("password123", e.getPasswordHash())).isTrue();

		mockMvc.perform(post("/admin/employees").with(user(admin())).with(csrf())
				.param("employeeCode", code).param("name", "重複").param("role", "STAFF")
				.param("hireDate", "2026-04-01").param("displayOrder", "11").param("password", "password123"))
				.andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("form", "employeeCode"));
	}

	@Test
	@DisplayName("パスワードが短い、退職日が入社日より前の登録は拒否される")
	void validation() throws Exception {
		mockMvc.perform(post("/admin/employees").with(user(admin())).with(csrf())
				.param("employeeCode", code()).param("name", "不正").param("role", "STAFF")
				.param("hireDate", "2026-04-01").param("retireDate", "2026-03-01")
				.param("displayOrder", "1").param("password", "short"))
				.andExpect(status().isOk())
				.andExpect(model().attributeHasFieldErrors("form", "password", "retireDate"));
	}

	@Test
	@DisplayName("編集ではパスワード空欄なら変更せず、入力すれば変更される")
	void editPassword() {
		String code = code();
		EmployeeForm f = new EmployeeForm();
		f.setEmployeeCode(code);
		f.setName("編集");
		f.setHireDate(LocalDate.of(2026, 4, 1));
		f.setPassword("password123");
		Employee e = service.create(f);
		String oldHash = e.getPasswordHash();

		f.setPassword("");
		f.setName("編集後");
		service.update(e.getId(), f, "ADM-T");
		assertThat(repository.findById(e.getId()).orElseThrow().getPasswordHash()).isEqualTo(oldHash);
		assertThat(repository.findById(e.getId()).orElseThrow().getName()).isEqualTo("編集後");

		f.setPassword("newpassword1");
		service.update(e.getId(), f, "ADM-T");
		assertThat(encoder.matches("newpassword1", repository.findById(e.getId()).orElseThrow().getPasswordHash())).isTrue();
	}

	@Test
	@DisplayName("無効化と再有効化ができ、自分自身は無効にできない")
	void toggle() {
		String code = code();
		EmployeeForm f = new EmployeeForm();
		f.setEmployeeCode(code);
		f.setName("切替");
		f.setHireDate(LocalDate.of(2026, 4, 1));
		f.setPassword("password123");
		Employee e = service.create(f);
		assertThat(service.toggleEnabled(e.getId(), "ADM-T")).isFalse();
		assertThat(service.toggleEnabled(e.getId(), "ADM-T")).isTrue();
		assertThatThrownBy(() -> service.toggleEnabled(e.getId(), code)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("在籍期間の判定(入社日・退職日を含む)")
	void employedOn() {
		Employee e = new Employee("X", "x", "h", Role.STAFF, LocalDate.of(2026, 4, 10), 1, java.time.LocalDateTime.now());
		assertThat(e.isEmployedOn(LocalDate.of(2026, 4, 9))).isFalse();
		assertThat(e.isEmployedOn(LocalDate.of(2026, 4, 10))).isTrue();
		e.updateProfile("x", Role.STAFF, LocalDate.of(2026, 4, 10), LocalDate.of(2026, 5, 20), 1, java.time.LocalDateTime.now());
		assertThat(e.isEmployedOn(LocalDate.of(2026, 5, 20))).isTrue();
		assertThat(e.isEmployedOn(LocalDate.of(2026, 5, 21))).isFalse();
	}

	@Test
	@DisplayName("編集画面が開ける")
	void editPageOpens() throws Exception {
		Long id = repository.findByEmployeeCode("A001").orElseThrow().getId();
		mockMvc.perform(get("/admin/employees/{id}/edit", id).with(user(admin()))).andExpect(status().isOk());
		mockMvc.perform(get("/admin/employees/new").with(user(admin()))).andExpect(status().isOk());
	}
}
