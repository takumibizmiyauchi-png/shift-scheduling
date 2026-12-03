package shift.scheduling.shift_scheduling.attendance;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** 追記のみ(削除メソッドは持たない)。 */
public interface TimeRecordEditRepository extends JpaRepository<TimeRecordEdit, Long> {

	List<TimeRecordEdit> findByDailyAttendanceIdOrderByIdAsc(Long dailyAttendanceId);
}
