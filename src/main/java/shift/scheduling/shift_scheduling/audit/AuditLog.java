package shift.scheduling.shift_scheduling.audit;

import java.time.LocalDateTime;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 監査ログ(audit_logs)。追記のみで、更新・削除はしない(@Immutable)。
 * パスワードは記録しない。
 */
@Entity
@Immutable
@Table(name = "audit_logs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private LocalDateTime occurredAt;

	/** 試行された社員ID。存在しない社員IDも、そのまま記録する。 */
	@Column(length = 50)
	private String attemptedEmployeeCode;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private AuditAction action;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private AuditResult result;

	@Column(length = 45)
	private String ipAddress;

	@Column(length = 500)
	private String userAgent;

	@Column(length = 500)
	private String detail;

	AuditLog(LocalDateTime occurredAt, String attemptedEmployeeCode, AuditAction action, AuditResult result,
			String ipAddress, String userAgent, String detail) {
		this.occurredAt = occurredAt;
		this.attemptedEmployeeCode = attemptedEmployeeCode;
		this.action = action;
		this.result = result;
		this.ipAddress = ipAddress;
		this.userAgent = userAgent;
		this.detail = detail;
	}
}
