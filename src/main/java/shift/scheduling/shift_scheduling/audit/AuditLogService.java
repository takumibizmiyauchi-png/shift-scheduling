package shift.scheduling.shift_scheduling.audit;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * 監査ログの記録と検索。
 * 記録は呼び出し元とは別のトランザクションで行い、呼び出し元が失敗してもログは残す。
 */
@Service
@RequiredArgsConstructor
public class AuditLogService {

	public static final int PAGE_SIZE = 50;

	private final AuditLogRepository auditLogRepository;
	private final Clock clock;

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void record(AuditAction action, AuditResult result, String employeeCode, ClientInfo client,
			String detail) {
		auditLogRepository.save(new AuditLog(
				LocalDateTime.now(clock),
				truncate(employeeCode, 50),
				action,
				result,
				truncate(client.ipAddress(), 45),
				truncate(client.userAgent(), 500),
				truncate(detail, 500)));
	}

	@Transactional(readOnly = true)
	public Page<AuditLog> search(String employeeCode, AuditAction action, int page) {
		String code = (employeeCode == null || employeeCode.isBlank()) ? null : employeeCode.trim();
		return auditLogRepository.search(code, action, PageRequest.of(Math.max(page, 0), PAGE_SIZE));
	}

	private static String truncate(String value, int max) {
		if (value == null) {
			return null;
		}
		return value.length() <= max ? value : value.substring(0, max);
	}
}
