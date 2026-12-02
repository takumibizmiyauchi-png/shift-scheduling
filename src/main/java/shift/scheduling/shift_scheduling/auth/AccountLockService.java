package shift.scheduling.shift_scheduling.auth;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.audit.AuditAction;
import shift.scheduling.shift_scheduling.audit.AuditLogService;
import shift.scheduling.shift_scheduling.audit.AuditResult;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.setting.SettingService;

/**
 * ログインの成功・失敗の記録と、ロックアウト・ロック解除(F01)。
 */
@Service
@RequiredArgsConstructor
public class AccountLockService {

	private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm");

	private final EmployeeRepository employeeRepository;
	private final SettingService settingService;
	private final AuditLogService auditLogService;
	private final Clock clock;

	/**
	 * 社員IDまたはパスワードの誤りを記録する。
	 *
	 * @return この失敗でロックした場合は true
	 */
	@Transactional
	public boolean recordFailure(String employeeCode, ClientInfo client) {
		Optional<Employee> found = employeeRepository.findByEmployeeCode(employeeCode);
		if (found.isEmpty()) {
			auditLogService.record(AuditAction.LOGIN, AuditResult.FAILURE, employeeCode, client, "未登録の社員ID");
			return false;
		}
		Employee employee = found.get();
		LocalDateTime now = LocalDateTime.now(clock);
		boolean locked = employee.recordLoginFailure(
				settingService.lockoutMaxAttempts(), settingService.lockoutDuration(), now);
		auditLogService.record(AuditAction.LOGIN, AuditResult.FAILURE, employeeCode, client,
				"パスワード誤り(連続" + employee.getFailedLoginCount() + "回目)");
		if (locked) {
			auditLogService.record(AuditAction.LOCK, AuditResult.SUCCESS, employeeCode, client,
					"ロック期限: " + employee.getLockedUntil().format(FORMAT));
		}
		return locked;
	}

	/** ログイン成功を記録し、失敗回数を0に戻す。 */
	@Transactional
	public void recordSuccess(String employeeCode, ClientInfo client) {
		employeeRepository.findByEmployeeCode(employeeCode)
				.ifPresent(e -> e.recordLoginSuccess(LocalDateTime.now(clock)));
		auditLogService.record(AuditAction.LOGIN, AuditResult.SUCCESS, employeeCode, client, null);
	}

	/** ロック中・無効などで、パスワード確認の前に拒否されたログインを記録する。 */
	public void recordRejected(String employeeCode, ClientInfo client, String reason) {
		auditLogService.record(AuditAction.LOGIN, AuditResult.FAILURE, employeeCode, client, reason);
	}

	/**
	 * 管理者によるロック解除。
	 *
	 * @return 解除した従業員の氏名
	 */
	@Transactional
	public String unlock(Long employeeId, String actorCode, ClientInfo client) {
		Employee employee = employeeRepository.findById(employeeId)
				.orElseThrow(() -> new IllegalArgumentException("従業員が見つかりません: " + employeeId));
		employee.unlock(LocalDateTime.now(clock));
		auditLogService.record(AuditAction.UNLOCK, AuditResult.SUCCESS, actorCode, client,
				"対象: " + employee.getEmployeeCode());
		return employee.getName();
	}
}
