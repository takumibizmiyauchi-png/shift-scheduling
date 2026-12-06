package shift.scheduling.shift_scheduling.event;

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
 * 予定の種別(F16)。employeeId が空なら全員共通の初期値、あれば本人用。
 * 削除せず、無効化する(過去の予定の表示を変えないため)。
 */
@Entity
@Table(name = "event_types")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventType {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column
	private Long employeeId;

	@Column(nullable = false, length = 30)
	private String name;

	@Column(nullable = false, length = 7)
	private String color;

	@Column(nullable = false)
	private int displayOrder;

	@Column(nullable = false)
	private boolean active = true;

	public EventType(Long employeeId, String name, String color, int displayOrder) {
		this.employeeId = employeeId;
		this.name = name;
		this.color = color;
		this.displayOrder = displayOrder;
	}

	public void change(String name, String color) {
		this.name = name;
		this.color = color;
	}

	public void changeActive(boolean active) {
		this.active = active;
	}

	/** 全員共通の初期値か。 */
	public boolean isShared() {
		return employeeId == null;
	}

	public boolean usableBy(Long viewerId) {
		return employeeId == null || employeeId.equals(viewerId);
	}
}
