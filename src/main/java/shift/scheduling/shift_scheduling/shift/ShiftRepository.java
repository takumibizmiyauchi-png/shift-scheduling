package shift.scheduling.shift_scheduling.shift;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ShiftRepository extends JpaRepository<Shift, Long> {

	Optional<Shift> findByEmployeeIdAndWorkDate(Long employeeId, LocalDate workDate);

	List<Shift> findByWorkDateBetween(LocalDate from, LocalDate to);
}
