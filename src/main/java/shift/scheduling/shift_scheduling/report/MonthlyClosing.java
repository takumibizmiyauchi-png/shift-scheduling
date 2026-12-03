package shift.scheduling.shift_scheduling.report;

import java.time.LocalDateTime;
import java.time.YearMonth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 月次の締め(monthly_closings)。行は消さない。取り消すと、その行に取消日時・取消者・理由を書き込む。
 * 取消後にもう一度締めると、新しい行が増える。取消日時が空の行がある月が「締め中」。
 */
@Entity
@Table(name = "monthly_closings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MonthlyClosing {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** YYYY-MM。 */
	@Column(nullable = false, length = 7)
	private String targetMonth;

	@Column(nullable = false)
	private LocalDateTime closedAt;

	@Column(nullable = false)
	private Long closedBy;

	private LocalDateTime reopenedAt;
	private Long reopenedBy;

	@Column(length = 500)
	private String reopenReason;

	public MonthlyClosing(YearMonth month, Long closedBy, LocalDateTime now) {
		this.targetMonth = month.toString();
		this.closedBy = closedBy;
		this.closedAt = now;
	}

	public boolean isActive() {
		return reopenedAt == null;
	}

	public void reopen(Long by, String reason, LocalDateTime now) {
		if (!isActive()) {
			throw new IllegalStateException("この締めは既に取り消されています");
		}
		this.reopenedBy = by;
		this.reopenReason = reason;
		this.reopenedAt = now;
	}
}
