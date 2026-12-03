package shift.scheduling.shift_scheduling.shifttype;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ShiftTypeRepository extends JpaRepository<ShiftType, Long> {

	List<ShiftType> findAllByOrderByDisplayOrderAscIdAsc();

	List<ShiftType> findAllByActiveTrueOrderByDisplayOrderAscIdAsc();
}
