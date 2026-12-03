package shift.scheduling.shift_scheduling.timerecord;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.Repository;

/**
 * 打刻の保存と検索。追記のみとするため、削除のメソッドを持たない Repository を継承する。
 * JpaRepository や JpaSpecificationExecutor は継承しないこと(削除メソッドが入る)。
 */
public interface TimeRecordRepository extends Repository<TimeRecord, Long> {

	TimeRecord save(TimeRecord record);

	/** その従業員の最新の打刻。 */
	Optional<TimeRecord> findFirstByEmployeeIdOrderByRecordedAtDescIdDesc(Long employeeId);

	List<TimeRecord> findByEmployeeIdAndWorkDateOrderByRecordedAtAscIdAsc(Long employeeId, LocalDate workDate);

	boolean existsByEmployeeIdAndRecordTypeAndWorkDate(Long employeeId, RecordType recordType, LocalDate workDate);
}
