package shift.scheduling.shift_scheduling.report;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** 締めの履歴は消さない(削除メソッドは持たない)。 */
public interface MonthlyClosingRepository extends JpaRepository<MonthlyClosing, Long> {

	Optional<MonthlyClosing> findFirstByTargetMonthAndReopenedAtIsNull(String targetMonth);

	List<MonthlyClosing> findByTargetMonthOrderByIdDesc(String targetMonth);
}
