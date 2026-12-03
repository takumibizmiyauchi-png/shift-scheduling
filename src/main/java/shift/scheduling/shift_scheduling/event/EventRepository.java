package shift.scheduling.shift_scheduling.event;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, Long> {

	/** 期間と重なる予定。 */
	List<Event> findByStartAtLessThanAndEndAtGreaterThanEqualOrderByStartAtAscIdAsc(LocalDateTime to, LocalDateTime from);
}
