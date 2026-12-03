package shift.scheduling.shift_scheduling.shifttype;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.employee.Role;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;

@SpringBootTest
@AutoConfigureMockMvc
class ShiftTypeTest {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private ShiftTypeService service;

	private static LoginUser admin() {
		return new LoginUser(1L, "ADM", "管理者", "x", Role.ADMIN, true, false);
	}

	private static LoginUser staff() {
		return new LoginUser(2L, "STF", "一般", "x", Role.STAFF, true, false);
	}

	@Test
	@DisplayName("初期データ6件が表示順に登録され、夜勤は翌日またぎになる")
	void initialData() {
		List<ShiftType> all = service.findAll();
		assertThat(all).extracting(ShiftType::getName)
				.containsSubsequence("通常", "早番", "遅番", "夜勤", "休日", "有給");
		ShiftType night = all.stream().filter(t -> t.getName().equals("夜勤")).findFirst().orElseThrow();
		assertThat(night.isOvernight()).isTrue();
		assertThat(all.stream().filter(t -> t.getName().equals("通常")).findFirst().orElseThrow().isOvernight())
				.isFalse();
	}

	@Test
	@DisplayName("休日・有給は時刻と休憩を持たない")
	void nonWorkHasNoTime() {
		ShiftType t = new ShiftType("休", ShiftCategory.DAY_OFF, LocalTime.of(8, 0), LocalTime.of(9, 0), 30, "#000000", 1);
		assertThat(t.getStartTime()).isNull();
		assertThat(t.getBreakMinutes()).isZero();
	}

	@Test
	@DisplayName("勤務で時刻が空なら入力エラー")
	void workRequiresTimes() {
		ShiftTypeForm form = new ShiftTypeForm();
		form.setName("テスト");
		form.setCategory(ShiftCategory.WORK);
		assertThat(ShiftTypeService.validateTimes(form)).isNotNull();
		form.setCategory(ShiftCategory.DAY_OFF);
		assertThat(ShiftTypeService.validateTimes(form)).isNull();
	}

	@Test
	@DisplayName("管理者は登録でき、並び替えと無効化もできる")
	void adminCanManage() throws Exception {
		mockMvc.perform(post("/admin/shift-types").with(SecurityMockMvcRequestPostProcessors.user(admin())).with(csrf())
				.param("name", "中番").param("category", "WORK").param("startTime", "10:00")
				.param("endTime", "19:00").param("breakMinutes", "60").param("color", "#112233"))
				.andExpect(status().is3xxRedirection());
		ShiftType created = service.findAll().stream().filter(t -> t.getName().equals("中番")).findFirst().orElseThrow();
		int before = created.getDisplayOrder();

		service.move(created.getId(), -1);
		assertThat(service.get(created.getId()).getDisplayOrder()).isEqualTo(before - 1);

		service.changeActive(created.getId(), false);
		assertThat(service.get(created.getId()).isActive()).isFalse();
	}

	@Test
	@DisplayName("勤務で時刻が空の登録はフォームに戻る")
	void invalidFormReturns() throws Exception {
		mockMvc.perform(post("/admin/shift-types").with(SecurityMockMvcRequestPostProcessors.user(admin())).with(csrf())
				.param("name", "不正").param("category", "WORK").param("breakMinutes", "60").param("color", "#112233"))
				.andExpect(status().isOk())
				.andExpect(view().name("admin/shift-type-form"))
				.andExpect(model().attributeHasFieldErrors("form", "startTime"));
	}

	@Test
	@DisplayName("一覧は管理者が開け、一般従業員は403")
	void permission() throws Exception {
		mockMvc.perform(get("/admin/shift-types").with(SecurityMockMvcRequestPostProcessors.user(admin())))
				.andExpect(status().isOk());
		mockMvc.perform(get("/admin/shift-types").with(SecurityMockMvcRequestPostProcessors.user(staff())))
				.andExpect(status().isForbidden());
	}
}
