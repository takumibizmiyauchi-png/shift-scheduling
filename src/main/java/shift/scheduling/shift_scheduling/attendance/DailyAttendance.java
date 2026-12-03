package shift.scheduling.shift_scheduling.attendance;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 勤務日報(daily_attendances)。出勤で「未確定」、退勤で「承認待ち」になる。
 * 勤務形態の名称・時刻・休憩は、退勤の確定時にコピーして持つ(後から勤務形態を編集しても変わらない)。
 */
@Entity
@Table(name = "daily_attendances", uniqueConstraints = @UniqueConstraint(columnNames = { "employee_id", "work_date" }))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DailyAttendance {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "employee_id", nullable = false)
	private Long employeeId;

	/** 勤務開始日(夜勤は出勤日)。 */
	@Column(name = "work_date", nullable = false)
	private LocalDate workDate;

	/** 予定外出勤なら null。 */
	private Long shiftId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private AttendanceStatus status;

	private LocalDateTime clockInAt;
	private LocalDateTime clockOutAt;

	@Column(length = 30)
	private String snapshotShiftName;
	private LocalTime snapshotStartTime;
	private LocalTime snapshotEndTime;
	private Integer snapshotBreakMinutes;

	private Integer workMinutes;
	private Integer scheduledMinutes;
	private Integer legalOvertimeMinutes;
	private Integer overtimeMinutes;
	private Integer lateNightMinutes;

	@Column(nullable = false)
	private boolean unscheduled;

	/** 警告の種類(カンマ区切り)。 */
	@Column(length = 200)
	private String warnings;

	private Long approvedBy;
	private LocalDateTime approvedAt;

	@Column(length = 500)
	private String rejectReason;

	/** 差戻し後の再提出につけたコメント。 */
	@Column(length = 500)
	private String resubmitComment;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	@Column(nullable = false)
	private LocalDateTime updatedAt;

	/** 同時更新の検知(承認と差戻しが同時に来た場合など)。 */
	@Version
	private Long version;

	/** 出勤の打刻で、未確定の日報を作る。 */
	public static DailyAttendance draft(Long employeeId, LocalDate workDate, Long shiftId, LocalDateTime clockIn) {
		DailyAttendance a = new DailyAttendance();
		a.employeeId = employeeId;
		a.workDate = workDate;
		a.shiftId = shiftId;
		a.unscheduled = shiftId == null;
		a.status = AttendanceStatus.DRAFT;
		a.clockInAt = clockIn;
		a.createdAt = clockIn;
		a.updatedAt = clockIn;
		return a;
	}

	/** 退勤の打刻で、計算結果を持って「承認待ち」にする。 */
	public void submit(LocalDateTime clockOut, WorkTimeCalculator.Schedule schedule, String shiftName,
			WorkTimeCalculator.Result result, List<AttendanceWarning> warningList) {
		requireStatus(AttendanceStatus.DRAFT);
		this.clockOutAt = clockOut;
		if (schedule != null) {
			this.snapshotShiftName = shiftName;
			this.snapshotStartTime = schedule.start();
			this.snapshotEndTime = schedule.end();
			this.snapshotBreakMinutes = schedule.breakMinutes();
		}
		this.workMinutes = result.workMinutes();
		this.scheduledMinutes = result.scheduledMinutes();
		this.legalOvertimeMinutes = result.legalOvertimeMinutes();
		this.overtimeMinutes = result.overtimeMinutes();
		this.lateNightMinutes = result.lateNightMinutes();
		this.warnings = warningList.stream().map(Enum::name).collect(Collectors.joining(","));
		this.status = AttendanceStatus.PENDING;
		this.updatedAt = clockOut;
	}

	public void approve(Long approverId, LocalDateTime now) {
		requireStatus(AttendanceStatus.PENDING);
		this.status = AttendanceStatus.APPROVED;
		this.approvedBy = approverId;
		this.approvedAt = now;
		this.updatedAt = now;
	}

	public void reject(String reason, LocalDateTime now) {
		requireStatus(AttendanceStatus.PENDING);
		this.status = AttendanceStatus.REJECTED;
		this.rejectReason = reason;
		this.resubmitComment = null;
		this.updatedAt = now;
	}

	/** 承認を取り消して、承認待ちに戻す。 */
	public void cancelApproval(LocalDateTime now) {
		requireStatus(AttendanceStatus.APPROVED);
		this.status = AttendanceStatus.PENDING;
		this.approvedBy = null;
		this.approvedAt = null;
		this.updatedAt = now;
	}

	/** 従業員がコメントを付けて再提出する。 */
	public void resubmit(String comment, LocalDateTime now) {
		requireStatus(AttendanceStatus.REJECTED);
		this.status = AttendanceStatus.PENDING;
		this.resubmitComment = comment;
		this.updatedAt = now;
	}

	/** 保存済みの警告。 */
	public List<AttendanceWarning> warningList() {
		if (warnings == null || warnings.isBlank()) {
			return List.of();
		}
		return Arrays.stream(warnings.split(",")).map(AttendanceWarning::valueOf).toList();
	}

	private void requireStatus(AttendanceStatus expected) {
		if (status != expected) {
			throw new IllegalStateException("この日報は「" + expected.getLabel() + "」ではないため、操作できません(現在: "
					+ status.getLabel() + ")");
		}
	}
}
