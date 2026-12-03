package shift.scheduling.shift_scheduling.timerecord;

import java.time.LocalDate;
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
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 打刻(time_records)。追記のみで、更新・削除はしない(@Immutable)。
 * 同じ勤務開始日に同じ種類の打刻は1件だけ(二重押しをDBでも防ぐ)。
 * 打刻の修正は、元の打刻を残したまま別の仕組み(開発手順8)で行う。
 */
@Entity
@Immutable
@Table(name = "time_records", uniqueConstraints = @UniqueConstraint(columnNames = { "employee_id", "record_type", "work_date" }))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TimeRecord {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "employee_id", nullable = false)
	private Long employeeId;

	@Enumerated(EnumType.STRING)
	@Column(name = "record_type", nullable = false, length = 20)
	private RecordType recordType;

	/** サーバー時刻(日本時間)。 */
	@Column(nullable = false)
	private LocalDateTime recordedAt;

	/** 勤務開始日。夜勤の退勤も出勤日に紐づける。 */
	@Column(name = "work_date", nullable = false)
	private LocalDate workDate;

	/** 紐づくシフト。シフト未登録(予定外出勤)なら null。 */
	private Long shiftId;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	public TimeRecord(Long employeeId, RecordType recordType, LocalDateTime recordedAt, LocalDate workDate,
			Long shiftId) {
		this.employeeId = employeeId;
		this.recordType = recordType;
		this.recordedAt = recordedAt;
		this.workDate = workDate;
		this.shiftId = shiftId;
		this.createdAt = recordedAt;
	}
}
