package shift.scheduling.shift_scheduling.leave;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

	List<LeaveRequest> findByEmployeeIdOrderByStartDateDescIdDesc(Long employeeId);

	List<LeaveRequest> findAllByOrderByIdDesc();

	long countByStatus(LeaveStatus status);

	List<LeaveRequest> findByEmployeeIdAndStatusInAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
			Long employeeId, java.util.Collection<LeaveStatus> statuses, LocalDate end, LocalDate start);
}
