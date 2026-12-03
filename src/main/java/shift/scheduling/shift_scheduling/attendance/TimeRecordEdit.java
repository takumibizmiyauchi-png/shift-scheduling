package shift.scheduling.shift_scheduling.attendance;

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
import shift.scheduling.shift_scheduling.timerecord.RecordType;

/** 打刻修正の履歴(time_record_edits)。追記のみ。元の打刻(time_records)は変えない。 */
@Entity
@Immutable
@Table(name = "time_record_edits")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TimeRecordEdit {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private Long dailyAttendanceId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private RecordType recordType;

	/** 修正前。打刻漏れの追加なら null。 */
	private LocalDateTime beforeAt;

	@Column(nullable = false)
	private LocalDateTime afterAt;

	@Column(nullable = false, length = 500)
	private String reason;

	@Column(nullable = false)
	private Long editedBy;

	@Column(nullable = false)
	private LocalDateTime editedAt;

	public TimeRecordEdit(Long dailyAttendanceId, RecordType recordType, LocalDateTime beforeAt, LocalDateTime afterAt,
			String reason, Long editedBy, LocalDateTime editedAt) {
		this.dailyAttendanceId = dailyAttendanceId;
		this.recordType = recordType;
		this.beforeAt = beforeAt;
		this.afterAt = afterAt;
		this.reason = reason;
		this.editedBy = editedBy;
		this.editedAt = editedAt;
	}
}
