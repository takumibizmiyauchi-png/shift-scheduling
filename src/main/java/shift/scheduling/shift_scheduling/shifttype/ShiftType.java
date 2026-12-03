package shift.scheduling.shift_scheduling.shifttype;

import java.time.LocalTime;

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
 * 勤務形態(shift_types)。物理削除はせず、active で無効化する。
 * 終了時刻が開始時刻以下なら、翌日にまたがる勤務(夜勤)として扱う。
 */
@Entity
@Table(name = "shift_types")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShiftType {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 30)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ShiftCategory category;

	/** 勤務以外は null。 */
	private LocalTime startTime;

	/** 勤務以外は null。 */
	private LocalTime endTime;

	@Column(nullable = false)
	private int breakMinutes;

	/** シフト表の表示色(#rrggbb)。 */
	@Column(nullable = false, length = 7)
	private String color;

	@Column(nullable = false)
	private int displayOrder;

	@Column(nullable = false)
	private boolean active;

	public ShiftType(String name, ShiftCategory category, LocalTime startTime, LocalTime endTime,
			int breakMinutes, String color, int displayOrder) {
		this.active = true;
		this.displayOrder = displayOrder;
		update(name, category, startTime, endTime, breakMinutes, color);
	}

	/** 内容を更新する。勤務以外の種類では時刻と休憩を持たない。 */
	public void update(String name, ShiftCategory category, LocalTime startTime, LocalTime endTime,
			int breakMinutes, String color) {
		this.name = name;
		this.category = category;
		boolean work = category.hasTime();
		this.startTime = work ? startTime : null;
		this.endTime = work ? endTime : null;
		this.breakMinutes = work ? breakMinutes : 0;
		this.color = color;
	}

	public void changeActive(boolean active) {
		this.active = active;
	}

	public void changeDisplayOrder(int displayOrder) {
		this.displayOrder = displayOrder;
	}

	/** 翌日にまたがる勤務か。 */
	public boolean isOvernight() {
		return startTime != null && endTime != null && !endTime.isAfter(startTime);
	}
}
