package shift.scheduling.shift_scheduling.shift;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 月ごとのシフト確定(shift_confirmations)。確定後の変更と、確定時の休日不足の警告を持つ。
 */
@Entity
@Table(name = "shift_confirmations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShiftConfirmation {

	/** YYYY-MM */
	@Id
	@Column(length = 7)
	private String targetMonth;

	@Column(nullable = false)
	private LocalDateTime confirmedAt;

	@Column(nullable = false)
	private Long confirmedBy;

	/** 確定後に変更あり(再確定が必要)。 */
	@Column(nullable = false)
	private boolean modifiedAfter;

	/** 確定時に出た休日不足の警告(1件1行)。 */
	@Column(length = 4000)
	private String holidayWarnings;

	public ShiftConfirmation(String targetMonth, LocalDateTime confirmedAt, Long confirmedBy, String holidayWarnings) {
		this.targetMonth = targetMonth;
		confirm(confirmedAt, confirmedBy, holidayWarnings);
	}

	public void confirm(LocalDateTime confirmedAt, Long confirmedBy, String holidayWarnings) {
		this.confirmedAt = confirmedAt;
		this.confirmedBy = confirmedBy;
		this.modifiedAfter = false;
		this.holidayWarnings = holidayWarnings;
	}

	public void markModified() {
		this.modifiedAfter = true;
	}
}
