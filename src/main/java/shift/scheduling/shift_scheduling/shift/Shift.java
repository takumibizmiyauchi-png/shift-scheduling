package shift.scheduling.shift_scheduling.shift;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * シフト(shifts)。1人1日1シフト。夜勤は勤務開始日に紐づける。
 */
@Entity
@Table(name = "shifts", uniqueConstraints = @UniqueConstraint(columnNames = { "employee_id", "work_date" }))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Shift {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "employee_id", nullable = false)
	private Long employeeId;

	@Column(name = "work_date", nullable = false)
	private LocalDate workDate;

	@Column(name = "shift_type_id", nullable = false)
	private Long shiftTypeId;

	/** 最終更新者(従業員ID)。 */
	@Column(nullable = false)
	private Long updatedBy;

	@Column(nullable = false)
	private LocalDateTime updatedAt;

	public Shift(Long employeeId, LocalDate workDate, Long shiftTypeId, Long updatedBy, LocalDateTime now) {
		this.employeeId = employeeId;
		this.workDate = workDate;
		this.shiftTypeId = shiftTypeId;
		this.updatedBy = updatedBy;
		this.updatedAt = now;
	}

	public void change(Long shiftTypeId, Long updatedBy, LocalDateTime now) {
		this.shiftTypeId = shiftTypeId;
		this.updatedBy = updatedBy;
		this.updatedAt = now;
	}
}
