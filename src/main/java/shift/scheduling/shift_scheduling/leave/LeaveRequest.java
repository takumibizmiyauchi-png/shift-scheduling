package shift.scheduling.shift_scheduling.leave;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 有給申請(leave_requests)。 */
@Entity
@Table(name = "leave_requests")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LeaveRequest {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private Long employeeId;

	@Column(nullable = false)
	private LocalDate startDate;

	@Column(nullable = false)
	private LocalDate endDate;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private LeaveType leaveType;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private LeaveStatus status;

	/** 申請理由(任意)。 */
	@Column(length = 500)
	private String comment;

	/** 却下の理由。 */
	@Column(length = 500)
	private String rejectReason;

	private Long approvedBy;
	private LocalDateTime approvedAt;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	@Version
	private Long version;

	public LeaveRequest(Long employeeId, LocalDate startDate, LocalDate endDate, LeaveType leaveType, String comment,
			LocalDateTime now) {
		this.employeeId = employeeId;
		this.startDate = startDate;
		this.endDate = endDate;
		this.leaveType = leaveType;
		this.comment = comment;
		this.status = LeaveStatus.PENDING;
		this.createdAt = now;
	}

	public void approve(Long approverId, LocalDateTime now) {
		requirePending();
		this.status = LeaveStatus.APPROVED;
		this.approvedBy = approverId;
		this.approvedAt = now;
	}

	public void reject(String reason, Long approverId, LocalDateTime now) {
		requirePending();
		this.status = LeaveStatus.REJECTED;
		this.rejectReason = reason;
		this.approvedBy = approverId;
		this.approvedAt = now;
	}

	private void requirePending() {
		if (status != LeaveStatus.PENDING) {
			throw new IllegalStateException("この申請は「承認待ち」ではありません(現在: " + status.getLabel() + ")");
		}
	}
}
