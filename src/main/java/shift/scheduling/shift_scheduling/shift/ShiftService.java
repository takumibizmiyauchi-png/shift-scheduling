package shift.scheduling.shift_scheduling.shift;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.audit.AuditAction;
import shift.scheduling.shift_scheduling.audit.AuditLogService;
import shift.scheduling.shift_scheduling.audit.AuditResult;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.shifttype.ShiftCategory;
import shift.scheduling.shift_scheduling.shifttype.ShiftType;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeRepository;

/** シフト作成(F04)と確定(休日チェック)。 */
@Service
@RequiredArgsConstructor
public class ShiftService {

	private final ShiftRepository shiftRepository;
	private final ShiftConfirmationRepository confirmationRepository;
	private final EmployeeRepository employeeRepository;
	private final ShiftTypeRepository shiftTypeRepository;
	private final HolidayChecker holidayChecker;
	private final AuditLogService auditLogService;
	private final Clock clock;

	/** シフト表の1セル。 */
	public record Cell(LocalDate date, boolean employed, Long shiftTypeId, String label, String color) {
	}

	/** シフト表の1行(従業員)。 */
	public record Row(Long employeeId, String employeeCode, String name, List<Cell> cells) {
	}

	/** 確定の状態。 */
	public record ConfirmationStatus(boolean confirmed, boolean modifiedAfter, LocalDateTime confirmedAt,
			List<String> warnings) {
	}

	/** 表に出す従業員: 有効で、対象月のどこかの日に在籍している人。表示順。 */
	List<Employee> employeesOf(YearMonth month) {
		LocalDate first = month.atDay(1);
		LocalDate last = month.atEndOfMonth();
		return employeeRepository.findAllByOrderByDisplayOrderAscIdAsc().stream()
				.filter(Employee::isEnabled)
				.filter(e -> !e.getHireDate().isAfter(last) && (e.getRetireDate() == null || !e.getRetireDate().isBefore(first)))
				.toList();
	}

	@Transactional(readOnly = true)
	public List<Row> rows(YearMonth month) {
		Map<Long, ShiftType> types = typesById();
		Map<Long, Map<LocalDate, Long>> assigned = new HashMap<>();
		for (Shift s : shiftRepository.findByWorkDateBetween(month.atDay(1), month.atEndOfMonth())) {
			assigned.computeIfAbsent(s.getEmployeeId(), k -> new HashMap<>()).put(s.getWorkDate(), s.getShiftTypeId());
		}
		return employeesOf(month).stream().map(e -> {
			List<Cell> cells = month.atDay(1).datesUntil(month.atEndOfMonth().plusDays(1)).map(d -> {
				Long typeId = assigned.getOrDefault(e.getId(), Map.of()).get(d);
				ShiftType t = typeId == null ? null : types.get(typeId);
				return new Cell(d, e.isEmployedOn(d), typeId, t == null ? "" : t.getName(), t == null ? "" : t.getColor());
			}).toList();
			return new Row(e.getId(), e.getEmployeeCode(), e.getName(), cells);
		}).toList();
	}

	/** 指定した従業員1人の、対象月の全日分のセル(月カレンダー用)。 */
	@Transactional(readOnly = true)
	public List<Cell> myCells(Long employeeId, YearMonth month) {
		Employee e = employeeRepository.findById(employeeId).orElseThrow();
		Map<Long, ShiftType> types = typesById();
		Map<LocalDate, Long> assigned = new HashMap<>();
		for (Shift s : shiftRepository.findByWorkDateBetween(month.atDay(1), month.atEndOfMonth())) {
			if (s.getEmployeeId().equals(employeeId)) {
				assigned.put(s.getWorkDate(), s.getShiftTypeId());
			}
		}
		return month.atDay(1).datesUntil(month.atEndOfMonth().plusDays(1)).map(d -> {
			Long typeId = assigned.get(d);
			ShiftType t = typeId == null ? null : types.get(typeId);
			return new Cell(d, e.isEmployedOn(d), typeId, t == null ? "" : t.getName(), t == null ? "" : t.getColor());
		}).toList();
	}

	@Transactional(readOnly = true)
	public ConfirmationStatus status(YearMonth month) {
		return confirmationRepository.findById(month.toString())
				.map(c -> new ConfirmationStatus(true, c.isModifiedAfter(), c.getConfirmedAt(),
						c.getHolidayWarnings() == null || c.getHolidayWarnings().isBlank() ? List.of()
								: List.of(c.getHolidayWarnings().split("\n"))))
				.orElse(new ConfirmationStatus(false, false, null, List.of()));
	}

	/**
	 * セルの勤務形態を変更する。shiftTypeId が null なら未入力に戻す。
	 * 確定済みの月なら「確定後に変更あり」にする。
	 *
	 * @throws IllegalArgumentException 従業員・勤務形態が不正、または在籍期間外の日
	 */
	@Transactional
	public boolean change(Long employeeId, LocalDate date, Long shiftTypeId, Employee actor, ClientInfo client) {
		Employee target = employeeRepository.findById(employeeId)
				.orElseThrow(() -> new IllegalArgumentException("従業員が見つかりません"));
		if (!target.isEmployedOn(date)) {
			throw new IllegalArgumentException("在籍期間外の日は変更できません");
		}
		ShiftType newType = null;
		if (shiftTypeId != null) {
			newType = shiftTypeRepository.findById(shiftTypeId)
					.orElseThrow(() -> new IllegalArgumentException("勤務形態が見つかりません"));
			if (!newType.isActive()) {
				throw new IllegalArgumentException("無効な勤務形態は選べません");
			}
		}
		LocalDateTime now = LocalDateTime.now(clock);
		Optional<Shift> existing = shiftRepository.findByEmployeeIdAndWorkDate(employeeId, date);
		Map<Long, ShiftType> types = typesById();
		String before = existing.map(s -> nameOf(types, s.getShiftTypeId())).orElse("未入力");
		String after = newType == null ? "未入力" : newType.getName();

		if (newType == null) {
			existing.ifPresent(shiftRepository::delete);
		} else if (existing.isPresent()) {
			existing.get().change(newType.getId(), actor.getId(), now);
		} else {
			shiftRepository.save(new Shift(employeeId, date, newType.getId(), actor.getId(), now));
		}

		boolean changed = !before.equals(after);
		boolean needReconfirm = false;
		if (changed) {
			Optional<ShiftConfirmation> c = confirmationRepository.findById(YearMonth.from(date).toString());
			if (c.isPresent()) {
				c.get().markModified();
				needReconfirm = true;
			}
			auditLogService.record(AuditAction.SHIFT_UPDATE, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
					"%s %s %s → %s".formatted(target.getEmployeeCode(), date, before, after));
		}
		return needReconfirm;
	}

	/** 確定前の休日チェック(保存しない)。 */
	@Transactional(readOnly = true)
	public List<HolidayChecker.Warning> checkHolidays(YearMonth month) {
		List<Employee> employees = employeesOf(month);
		Map<Long, ShiftType> types = typesById();
		Map<Long, Map<LocalDate, ShiftCategory>> categories = new HashMap<>();
		for (Shift s : shiftRepository.findByWorkDateBetween(HolidayChecker.firstWeekStart(month),
				HolidayChecker.lastWeekEnd(month))) {
			ShiftType t = types.get(s.getShiftTypeId());
			if (t != null) {
				categories.computeIfAbsent(s.getEmployeeId(), k -> new HashMap<>()).put(s.getWorkDate(), t.getCategory());
			}
		}
		return holidayChecker.check(month, employees, categories);
	}

	/** 月のシフトを確定する。休日不足の警告があっても確定する(警告は記録する)。 */
	@Transactional
	public List<HolidayChecker.Warning> confirm(YearMonth month, Employee actor, ClientInfo client) {
		List<HolidayChecker.Warning> warnings = checkHolidays(month);
		String text = warnings.stream().map(HolidayChecker.Warning::message).collect(Collectors.joining("\n"));
		LocalDateTime now = LocalDateTime.now(clock);
		ShiftConfirmation c = confirmationRepository.findById(month.toString()).orElse(null);
		if (c == null) {
			confirmationRepository.save(new ShiftConfirmation(month.toString(), now, actor.getId(), text));
		} else {
			c.confirm(now, actor.getId(), text);
		}
		auditLogService.record(AuditAction.SHIFT_CONFIRM, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
				"%s 休日不足の警告 %d件".formatted(month, warnings.size()));
		return warnings;
	}

	/** 凡例用に、無効なものも含めて表示順で返す。 */
	@Transactional(readOnly = true)
	public List<ShiftType> allTypes() {
		return shiftTypeRepository.findAllByOrderByDisplayOrderAscIdAsc();
	}

	public List<ShiftType> activeTypes() {
		return shiftTypeRepository.findAllByActiveTrueOrderByDisplayOrderAscIdAsc();
	}

	private Map<Long, ShiftType> typesById() {
		return shiftTypeRepository.findAll().stream().collect(Collectors.toMap(ShiftType::getId, Function.identity()));
	}

	private static String nameOf(Map<Long, ShiftType> types, Long id) {
		ShiftType t = types.get(id);
		return t == null ? "不明" : t.getName();
	}
}
