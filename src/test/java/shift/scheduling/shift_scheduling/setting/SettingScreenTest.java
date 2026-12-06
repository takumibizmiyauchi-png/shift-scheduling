package shift.scheduling.shift_scheduling.setting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.employee.Role;

@SpringBootTest
@AutoConfigureMockMvc
class SettingScreenTest {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private SettingService settingService;
	@Autowired
	private EmployeeRepository employeeRepository;

	private LoginUser admin() {
		Employee e = employeeRepository.findAll().stream().filter(x -> x.getRole() == Role.ADMIN).findFirst()
				.orElseThrow();
		return new LoginUser(e.getId(), e.getEmployeeCode(), e.getName(), "x", Role.ADMIN, true, false);
	}

	@AfterEach
	void restore() {
		// 他のテストに影響しないよう、変えた項目を初期値に戻す
		Employee actor = employeeRepository.findAll().stream().filter(x -> x.getRole() == Role.ADMIN).findFirst()
				.orElseThrow();
		settingService.update(java.util.Map.of(
				SettingKey.WARNING_SCHEDULE_DIFF_MINUTES.key(), "30",
				SettingKey.LOCKOUT_MAX_ATTEMPTS.key(), "5"), actor,
				new shift.scheduling.shift_scheduling.audit.ClientInfo("127.0.0.1", "test"));
	}

	@Test
	@DisplayName("管理者は設定画面を開け、全項目が表示される")
	void adminSeesAll() throws Exception {
		String html = mockMvc.perform(get("/admin/settings").with(user(admin())))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("ロックまでの失敗回数")))
				.andReturn().getResponse().getContentAsString();
		for (SettingKey k : SettingKey.values()) {
			assertThat(html).contains(k.description());
		}
	}

	@Test
	@DisplayName("一般の従業員は設定画面を開けない(403)")
	void staffForbidden() throws Exception {
		LoginUser staff = new LoginUser(9999L, "STF", "一般", "x", Role.STAFF, true, false);
		mockMvc.perform(get("/admin/settings").with(user(staff))).andExpect(status().isForbidden());
		mockMvc.perform(post("/admin/settings").with(user(staff)).with(csrf())
				.param("lockout.max_attempts", "1")).andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("値を変更して保存でき、読み出しにも反映される")
	void saveAndRead() throws Exception {
		mockMvc.perform(post("/admin/settings").with(user(admin())).with(csrf())
				.param("warning.schedule_diff_minutes", "45"))
				.andExpect(status().is3xxRedirection());
		assertThat(settingService.scheduleDiffMinutes()).isEqualTo(45);
	}

	@Test
	@DisplayName("不正な値(範囲外・文字)は保存されず、他の項目も保存されない")
	void invalidRejected() throws Exception {
		mockMvc.perform(post("/admin/settings").with(user(admin())).with(csrf())
				.param("lockout.max_attempts", "0")
				.param("warning.schedule_diff_minutes", "abc"))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("保存されていません")));
		assertThat(settingService.lockoutMaxAttempts()).isEqualTo(5);
		mockMvc.perform(post("/admin/settings").with(user(admin())).with(csrf())
				.param("lockout.max_attempts", "7")
				.param("warning.schedule_diff_minutes", "abc"))
				.andExpect(status().isOk());
		assertThat(settingService.lockoutMaxAttempts()).isEqualTo(5);
	}

	@Test
	@DisplayName("割増率は小数2桁にそろえ、範囲外と選択肢外は拒否する")
	void normalize() {
		assertThat(SettingKey.PREMIUM_OVERTIME_RATE.normalize("1.5")).isEqualTo("1.50");
		assertThat(SettingKey.PREMIUM_OVERTIME_RATE.normalize("0.9")).isNull();
		assertThat(SettingKey.CSV_PROFILE.normalize("freee")).isNull();
		assertThat(SettingKey.CSV_ALLOW_WITH_PENDING.normalize("yes")).isNull();
		assertThat(SettingKey.LOCKOUT_MAX_ATTEMPTS.normalize(" 8 ")).isEqualTo("8");
	}
}
