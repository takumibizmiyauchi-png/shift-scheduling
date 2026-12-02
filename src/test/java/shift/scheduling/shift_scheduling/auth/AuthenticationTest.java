package shift.scheduling.shift_scheduling.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import shift.scheduling.shift_scheduling.audit.AuditAction;
import shift.scheduling.shift_scheduling.audit.AuditLog;
import shift.scheduling.shift_scheduling.audit.AuditLogRepository;
import shift.scheduling.shift_scheduling.audit.AuditResult;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.employee.Role;
import shift.scheduling.shift_scheduling.support.MutableClock;
import shift.scheduling.shift_scheduling.support.TestClockConfig;

/**
 * 認証・ロックアウト・権限・監査ログのテスト(要件定義書 4.3 テスト観点)。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class AuthenticationTest {

	private static final String PASSWORD = "correct-password";
	private static final AtomicInteger SEQ = new AtomicInteger();

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private EmployeeRepository employeeRepository;
	@Autowired
	private AuditLogRepository auditLogRepository;
	@Autowired
	private PasswordEncoder passwordEncoder;
	@Autowired
	private MutableClock clock;

	@BeforeEach
	void resetClock() {
		clock.setInstant(TestClockConfig.BASE_TIME);
	}

	@Test
	@DisplayName("正しい社員IDとパスワードでログインでき、失敗回数が0に戻る")
	void loginSuccessResetsFailureCount() throws Exception {
		Employee e = createEmployee(Role.STAFF);
		login(e.getEmployeeCode(), "wrong").andExpect(redirectedUrl("/login?error"));
		login(e.getEmployeeCode(), "wrong").andExpect(redirectedUrl("/login?error"));
		assertThat(reload(e).getFailedLoginCount()).isEqualTo(2);

		login(e.getEmployeeCode(), PASSWORD).andExpect(redirectedUrl("/home"));

		assertThat(reload(e).getFailedLoginCount()).isZero();
		assertThat(logsOf(e.getEmployeeCode()))
				.extracting(AuditLog::getAction, AuditLog::getResult)
				.containsExactly(
						org.assertj.core.groups.Tuple.tuple(AuditAction.LOGIN, AuditResult.FAILURE),
						org.assertj.core.groups.Tuple.tuple(AuditAction.LOGIN, AuditResult.FAILURE),
						org.assertj.core.groups.Tuple.tuple(AuditAction.LOGIN, AuditResult.SUCCESS));
	}

	@Test
	@DisplayName("4回失敗まではロックされない")
	void fourFailuresDoNotLock() throws Exception {
		Employee e = createEmployee(Role.STAFF);
		for (int i = 0; i < 4; i++) {
			login(e.getEmployeeCode(), "wrong").andExpect(redirectedUrl("/login?error"));
		}
		assertThat(reload(e).getLockedUntil()).isNull();
		login(e.getEmployeeCode(), PASSWORD).andExpect(redirectedUrl("/home"));
	}

	@Test
	@DisplayName("5回目の失敗でロックされ、正しいパスワードでもログインできない")
	void fifthFailureLocksAccount() throws Exception {
		Employee e = createEmployee(Role.STAFF);
		for (int i = 0; i < 4; i++) {
			login(e.getEmployeeCode(), "wrong");
		}
		login(e.getEmployeeCode(), "wrong").andExpect(redirectedUrl("/login?locked"));

		Employee locked = reload(e);
		assertThat(locked.getFailedLoginCount()).isEqualTo(5);
		assertThat(locked.getLockedUntil()).isEqualTo(now().plusHours(12));
		assertThat(logsOf(e.getEmployeeCode())).extracting(AuditLog::getAction).contains(AuditAction.LOCK);

		login(e.getEmployeeCode(), PASSWORD).andExpect(redirectedUrl("/login?locked"));
	}

	@Test
	@DisplayName("ロックから12時間経過すると、ログインできる")
	void lockExpiresAfter12Hours() throws Exception {
		Employee e = createEmployee(Role.STAFF);
		for (int i = 0; i < 5; i++) {
			login(e.getEmployeeCode(), "wrong");
		}
		clock.advance(Duration.ofHours(12).minusMinutes(1));
		login(e.getEmployeeCode(), PASSWORD).andExpect(redirectedUrl("/login?locked"));

		clock.advance(Duration.ofMinutes(1));
		login(e.getEmployeeCode(), PASSWORD).andExpect(redirectedUrl("/home"));
		assertThat(reload(e).getLockedUntil()).isNull();
	}

	@Test
	@DisplayName("ロック期限が切れた後の失敗は、回数を1から数え直す")
	void failureAfterLockExpiryStartsOver() throws Exception {
		Employee e = createEmployee(Role.STAFF);
		for (int i = 0; i < 5; i++) {
			login(e.getEmployeeCode(), "wrong");
		}
		clock.advance(Duration.ofHours(12));

		login(e.getEmployeeCode(), "wrong").andExpect(redirectedUrl("/login?error"));

		Employee after = reload(e);
		assertThat(after.getFailedLoginCount()).isEqualTo(1);
		assertThat(after.getLockedUntil()).isNull();
	}

	@Test
	@DisplayName("管理者がロックを解除すると、すぐにログインできる")
	void adminCanUnlock() throws Exception {
		Employee admin = createEmployee(Role.ADMIN);
		Employee e = createEmployee(Role.STAFF);
		for (int i = 0; i < 5; i++) {
			login(e.getEmployeeCode(), "wrong");
		}

		mockMvc.perform(post("/admin/employees/{id}/unlock", e.getId()).with(user(principal(admin))).with(csrf()))
				.andExpect(redirectedUrl("/admin/employees"));

		Employee unlocked = reload(e);
		assertThat(unlocked.getLockedUntil()).isNull();
		assertThat(unlocked.getFailedLoginCount()).isZero();
		assertThat(logsOf(admin.getEmployeeCode()))
				.extracting(AuditLog::getAction, AuditLog::getDetail)
				.containsExactly(org.assertj.core.groups.Tuple.tuple(AuditAction.UNLOCK, "対象: " + e.getEmployeeCode()));
		login(e.getEmployeeCode(), PASSWORD).andExpect(redirectedUrl("/home"));
	}

	@Test
	@DisplayName("存在しない社員IDでの失敗も、共通の文言で拒否し監査ログに残す")
	void unknownEmployeeCodeIsLogged() throws Exception {
		String code = "NOBODY" + SEQ.incrementAndGet();
		login(code, "whatever").andExpect(redirectedUrl("/login?error"));

		assertThat(logsOf(code))
				.extracting(AuditLog::getAction, AuditLog::getResult, AuditLog::getDetail)
				.containsExactly(org.assertj.core.groups.Tuple.tuple(AuditAction.LOGIN, AuditResult.FAILURE, "未登録の社員ID"));
	}

	@Test
	@DisplayName("無効化した従業員は、正しいパスワードでもログインできない")
	void disabledEmployeeCannotLogin() throws Exception {
		Employee e = createEmployee(Role.STAFF);
		e.disable(now());
		employeeRepository.save(e);

		login(e.getEmployeeCode(), PASSWORD).andExpect(redirectedUrl("/login?error"));
	}

	@Test
	@DisplayName("監査ログにパスワードを記録しない")
	void passwordIsNeverLogged() throws Exception {
		Employee e = createEmployee(Role.STAFF);
		String secret = "secret-" + SEQ.incrementAndGet();
		login(e.getEmployeeCode(), secret);

		assertThat(logsOf(e.getEmployeeCode()))
				.allSatisfy(log -> assertThat(String.valueOf(log.getDetail())).doesNotContain(secret));
	}

	@Test
	@DisplayName("STAFF が管理者URLを直接開くと 403 になる")
	void staffCannotOpenAdminPages() throws Exception {
		Employee staff = createEmployee(Role.STAFF);
		mockMvc.perform(get("/admin/employees").with(user(principal(staff)))).andExpect(status().isForbidden());
		mockMvc.perform(get("/admin/audit-logs").with(user(principal(staff)))).andExpect(status().isForbidden());
		mockMvc.perform(get("/home").with(user(principal(staff)))).andExpect(status().isOk());
	}

	@Test
	@DisplayName("ADMIN は管理者ページを開ける")
	void adminCanOpenAdminPages() throws Exception {
		Employee admin = createEmployee(Role.ADMIN);
		mockMvc.perform(get("/admin/employees").with(user(principal(admin)))).andExpect(status().isOk());
		mockMvc.perform(get("/admin/audit-logs").with(user(principal(admin)))).andExpect(status().isOk());
	}

	@Test
	@DisplayName("ログインしていないとログイン画面へ移動する")
	void anonymousIsRedirectedToLogin() throws Exception {
		mockMvc.perform(get("/home")).andExpect(redirectedUrl("/login"));
		mockMvc.perform(get("/login")).andExpect(status().isOk());
	}

	// ---- 補助メソッド ----

	private ResultActions login(String code, String password) throws Exception {
		return mockMvc.perform(formLogin("/login").userParameter("employeeCode").user(code).password(password));
	}

	private Employee createEmployee(Role role) {
		String code = "T" + SEQ.incrementAndGet();
		return employeeRepository.save(new Employee(code, "テスト " + code, passwordEncoder.encode(PASSWORD), role,
				LocalDate.of(2026, 4, 1), 100, now()));
	}

	private Employee reload(Employee e) {
		return employeeRepository.findById(e.getId()).orElseThrow();
	}

	private List<AuditLog> logsOf(String code) {
		return auditLogRepository.findByAttemptedEmployeeCodeOrderByIdAsc(code);
	}

	private LocalDateTime now() {
		return LocalDateTime.now(clock);
	}

	private static LoginUser principal(Employee e) {
		return new LoginUser(e.getId(), e.getEmployeeCode(), e.getName(), e.getPasswordHash(), e.getRole(), true,
				false);
	}
}
