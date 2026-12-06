package shift.scheduling.shift_scheduling.event;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EventTypeRepository extends JpaRepository<EventType, Long> {

	/** 全員共通の種別と、本人用の種別。 */
	List<EventType> findByEmployeeIdIsNullOrEmployeeIdOrderByDisplayOrderAscIdAsc(Long employeeId);

	long countByEmployeeIdIsNull();

	long countByEmployeeId(Long employeeId);
}
