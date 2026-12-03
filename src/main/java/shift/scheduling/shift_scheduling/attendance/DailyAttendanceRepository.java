package shift.scheduling.shift_scheduling.attendance;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyAttendanceRepository extends JpaRepository<DailyAttendance, Long> {

	Optional<DailyAttendance> findByEmployeeIdAndWorkDate(Long employeeId, LocalDate workDate);

	List<DailyAttendance> findByWorkDateBetweenOrderByWorkDateAscEmployeeIdAsc(LocalDate from, LocalDate to);

	List<DailyAttendance> findByEmployeeIdAndWorkDateBetweenOrderByWorkDateDesc(Long employeeId, LocalDate from, LocalDate to);

	long countByStatus(AttendanceStatus status);

	long countByEmployeeIdAndStatus(Long employeeId, AttendanceStatus status);
}
