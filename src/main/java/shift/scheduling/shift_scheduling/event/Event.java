package shift.scheduling.shift_scheduling.event;

import java.time.LocalDateTime;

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

/** スケジュール(events)。 */
@Entity
@Table(name = "events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Event {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 予定の持ち主。 */
	@Column(nullable = false)
	private Long employeeId;

	/** 登録者(管理者の代理登録がある)。 */
	@Column(nullable = false)
	private Long createdBy;

	@Column(nullable = false)
	private LocalDateTime startAt;

	@Column(nullable = false)
	private LocalDateTime endAt;

	@Column(nullable = false, length = 100)
	private String title;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private EventVisibility visibility;

	@Column(length = 100)
	private String location;

	@Column(length = 1000)
	private String memo;

	/** 予定の種別(event_types)。付けない場合は空。 */
	@Column
	private Long eventTypeId;

	public Event(Long employeeId, Long createdBy, LocalDateTime startAt, LocalDateTime endAt, String title,
			EventVisibility visibility) {
		this.employeeId = employeeId;
		this.createdBy = createdBy;
		change(startAt, endAt, title, visibility, null, null, null);
	}

	public void change(LocalDateTime startAt, LocalDateTime endAt, String title, EventVisibility visibility,
			String location, String memo, Long eventTypeId) {
		this.startAt = startAt;
		this.endAt = endAt;
		this.title = title;
		this.visibility = visibility;
		this.location = location;
		this.memo = memo;
		this.eventTypeId = eventTypeId;
	}

	/** 持ち主・登録者・全員公開のいずれかなら見られる。 */
	public boolean visibleTo(Long viewerId) {
		return visibility == EventVisibility.PUBLIC || employeeId.equals(viewerId) || createdBy.equals(viewerId);
	}
}
