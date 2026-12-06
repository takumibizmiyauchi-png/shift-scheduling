package shift.scheduling.shift_scheduling.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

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

/** スケジュールの拡張(場所・メモ・種別、今日と今週の一覧、出勤時の予定表示)の確認。 */
@SpringBootTest
@AutoConfigureMockMvc
class ScheduleExtensionTest {

	@Autowired private MockMvc mockMvc;
	@Autowired private EventService eventService;
	@Autowired private EventTypeService typeService;
	@Autowired private EventTypeRepository typeRepository;
	@Autowired private EmployeeRepository employeeRepository;
	@Autowired private shift.scheduling.shift_scheduling.timerecord.ClockService clockService;

	private Employee newEmployee(Role role) {
		String code = "E" + UUID.randomUUID().toString().substring(0, 8);
		Employee e = new Employee(code, "試験 " + code, "x", role, LocalDate.of(2026, 12, 1), 0,
				LocalDateTime.of(2026, 12, 1, 0, 0));
		// 他のテスト(休日チェックなど)に影響しないよう、2026年12月だけ在籍にする
		e.updateProfile(e.getName(), role, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), 0,
				LocalDateTime.of(2026, 12, 1, 0, 0));
		return employeeRepository.save(e);
	}

	private static LoginUser login(Employee e) {
		return new LoginUser(e.getId(), e.getEmployeeCode(), e.getName(), "x", e.getRole(), true, false);
	}

	private static EventForm form(String title, String start, String end) {
		EventForm f = new EventForm();
		f.setTitle(title);
		f.setStartAt(start);
		f.setEndAt(end);
		f.setVisibility("PRIVATE");
		return f;
	}

	@Test
	@DisplayName("全員共通の初期の種別があり、本人は自分用を追加でき、他人には見えない")
	void typesAreOwnedByPerson() {
		Employee a = newEmployee(Role.STAFF);
		Employee b = newEmployee(Role.STAFF);
		assertThat(typeService.activeFor(a.getId())).extracting(EventType::getName).contains("ミーティング", "打ち合わせ", "納期");
		typeService.create("研修", "#10b981", a.getId());
		assertThat(typeService.activeFor(a.getId())).extracting(EventType::getName).contains("研修");
		assertThat(typeService.activeFor(b.getId())).extracting(EventType::getName).doesNotContain("研修");
	}

	@Test
	@DisplayName("全員共通の種別は変更できず、他人の種別も変更できない。名前・色の検査もする")
	void typeRules() {
		Employee a = newEmployee(Role.STAFF);
		Employee b = newEmployee(Role.STAFF);
		EventType shared = typeRepository.findByEmployeeIdIsNullOrEmployeeIdOrderByDisplayOrderAscIdAsc(a.getId()).get(0);
		assertThatThrownBy(() -> typeService.update(shared.getId(), "改名", "#000000", a.getId()))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> typeService.toggleActive(shared.getId(), a.getId()))
				.isInstanceOf(IllegalArgumentException.class);
		EventType mine = typeService.create("自分用", "#112233", a.getId());
		assertThatThrownBy(() -> typeService.update(mine.getId(), "乗っ取り", "#112233", b.getId()))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> typeService.create(" ", "#112233", a.getId())).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> typeService.create("色不正", "red", a.getId())).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("無効にした種別は新しい予定に付けられないが、過去の予定には残る")
	void inactiveTypeStaysOnOldEvents() {
		Employee a = newEmployee(Role.STAFF);
		EventType t = typeService.create("一時", "#445566", a.getId());
		EventForm f = form("種別付き", "2030-03-04T10:00", "2030-03-04T11:00");
		f.setEventTypeId(t.getId());
		Event e = eventService.create(f, a);
		typeService.toggleActive(t.getId(), a.getId());
		assertThatThrownBy(() -> eventService.create(f, a)).isInstanceOf(IllegalArgumentException.class);
		// 編集では、すでに付いている無効な種別はそのまま残せる
		f.setLocation("会議室A");
		f.setMemo("資料を持参");
		eventService.update(e.getId(), f, a);
		Event after = eventService.get(e.getId(), a);
		assertThat(after.getEventTypeId()).isEqualTo(t.getId());
		assertThat(after.getLocation()).isEqualTo("会議室A");
		assertThat(after.getMemo()).isEqualTo("資料を持参");
	}

	@Test
	@DisplayName("他人の本人用の種別は予定に付けられない")
	void cannotUseOthersType() {
		Employee a = newEmployee(Role.STAFF);
		Employee b = newEmployee(Role.STAFF);
		EventType t = typeService.create("Aだけ", "#445566", a.getId());
		EventForm f = form("x", "2030-03-04T10:00", "2030-03-04T11:00");
		f.setEventTypeId(t.getId());
		assertThatThrownBy(() -> eventService.create(f, b)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("場所とメモは文字数を検査する")
	void lengthChecks() {
		Employee a = newEmployee(Role.STAFF);
		EventForm f = form("x", "2030-03-04T10:00", "2030-03-04T11:00");
		f.setLocation("あ".repeat(101));
		assertThatThrownBy(() -> eventService.create(f, a)).isInstanceOf(IllegalArgumentException.class);
		f.setLocation("");
		f.setMemo("い".repeat(1001));
		assertThatThrownBy(() -> eventService.create(f, a)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("その日の予定は、本人のものと全員公開だけが見え、他人の本人のみは見えない")
	void dayVisibility() {
		Employee a = newEmployee(Role.STAFF);
		Employee b = newEmployee(Role.STAFF);
		LocalDate d = LocalDate.of(2030, 5, 6);
		eventService.create(form("Aの非公開", "2030-05-06T09:00", "2030-05-06T10:00"), a);
		EventForm pub = form("Aの公開", "2030-05-06T11:00", "2030-05-06T12:00");
		pub.setVisibility("PUBLIC");
		eventService.create(pub, a);
		assertThat(eventService.day(a.getId(), d)).extracting(v -> v.event().getTitle())
				.containsExactly("Aの非公開", "Aの公開");
		assertThat(eventService.day(b.getId(), d)).extracting(v -> v.event().getTitle()).containsExactly("Aの公開");
		assertThat(eventService.day(a.getId(), d.plusDays(1))).isEmpty();
	}

	@Test
	@DisplayName("スケジュール画面に本日・今週の予定と種別の管理への入口が出て、種別の管理画面を開ける")
	void screens() throws Exception {
		Employee a = newEmployee(Role.STAFF);
		mockMvc.perform(get("/events").with(user(login(a))))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("本日の予定")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("今週の予定")))
				.andExpect(content().string(org.hamcrest.Matchers.containsString("種別の管理")));
		mockMvc.perform(get("/events/types").with(user(login(a))))
				.andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("全員共通")));
		mockMvc.perform(post("/events/types").with(user(login(a))).with(csrf())
				.param("name", "画面から").param("color", "#abcdef"))
				.andExpect(status().is3xxRedirection());
		assertThat(typeService.listFor(a.getId())).extracting(EventType::getName).contains("画面から");
		mockMvc.perform(get("/events/new").with(user(login(a)))).andExpect(status().isOk())
				.andExpect(content().string(org.hamcrest.Matchers.containsString("場所")));
	}

	@Test
	@DisplayName("出勤中の出勤登録画面に本日の予定が出る(出勤前は出さない)")
	void clockShowsTodayEvents() throws Exception {
		Employee a = newEmployee(Role.STAFF);
		// テストの時計は固定されている場合があるため、画面の勤務日と同じ日付を使う
		LocalDate clockToday = clockService.status(a.getId()).workDate();
		eventService.create(form("出勤時に見る予定", clockToday + "T00:00", clockToday + "T23:30"), a);
		String before = mockMvc.perform(get("/clock").with(user(login(a)))).andReturn().getResponse().getContentAsString();
		assertThat(before).doesNotContain("出勤時に見る予定");
		clockService.clockIn(a.getId(), new shift.scheduling.shift_scheduling.audit.ClientInfo("127.0.0.1", "test"));
		String after = mockMvc.perform(get("/clock").with(user(login(a)))).andReturn().getResponse().getContentAsString();
		assertThat(after).contains("本日の予定").contains("出勤時に見る予定");
	}
}
