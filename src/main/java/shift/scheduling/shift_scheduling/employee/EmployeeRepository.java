package shift.scheduling.shift_scheduling.employee;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

	Optional<Employee> findByEmployeeCode(String employeeCode);

	long countByRoleAndEnabledTrue(Role role);

	boolean existsByEmployeeCode(String employeeCode);

	List<Employee> findAllByOrderByDisplayOrderAscIdAsc();
}
