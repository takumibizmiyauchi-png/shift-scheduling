package shift.scheduling.shift_scheduling.timerecord;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.attendance.AttendanceService;
import shift.scheduling.shift_scheduling.audit.AuditAction;
import shift.scheduling.shift_scheduling.audit.AuditLogService;
import shift.scheduling.shift_scheduling.audit.AuditResult;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.report.MonthlyClosingService;
import shift.scheduling.shift_scheduling.shift.Shift;
import shift.scheduling.shift_scheduling.shift.ShiftRepository;
import shift.scheduling.shift_scheduling.shifttype.ShiftCategory;
import shift.scheduling.shift_scheduling.shifttype.ShiftType;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeRepository;

/**
 * 出勤登録(F06)。画面の状態はサーバーが毎回判定し直し、不正な打刻は拒否する。
 * 打刻時刻はサーバー時刻(Clock)のみを使う。
 */
@Service
@RequiredArgsConstructor
public class ClockService {

	private final TimeRecordRepository timeRecordRepository;
	private final ShiftRepository shiftRepository;
	private final ShiftTypeRepository shiftTypeRepository;
	private final EmployeeRepository employeeRepository;
	private final AttendanceService attendanceService;
	private final MonthlyClosingService closingService;
	private final AuditLogService auditLogService;
	private final Clock clock;

	/** 画面に出す内容。 */
	public record ClockStatus(ClockState state, LocalDate workDate, ShiftType shiftType,
			boolean unplanned, List<TimeRecord> records) {
	}

	@Transactional(readOnly = true)
	public ClockStatus status(Long employeeId) {
		LocalDate today = LocalDate.now(clock);
		Optional<TimeRecord> last = timeRecordRepository.findFirstByEmployeeIdOrderByRecordedAtDescIdDesc(employeeId);
		ClockState state = stateOf(last, today);
		// 出勤済みなら、その勤務開始日(夜勤は前日のことがある)を基準にする
		LocalDate workDate = state == ClockState.CLOCKED_IN ? last.get().getWorkDate() : today;
		ShiftType type = workShiftType(employeeId, workDate).orElse(null);
		List<TimeRecord> records = timeRecordRepository
				.findByEmployeeIdAndWorkDateOrderByRecordedAtAscIdAsc(employeeId, workDate);
		return new ClockStatus(state, workDate, type, type == null, records);
	}

	/** 未退勤の直近の出勤を先に探す。なければ、今日の退勤があれば完了、なければ未出勤。 */
	static ClockState stateOf(Optional<TimeRecord> last, LocalDate today) {
		if (last.isPresent()) {
			TimeRecord r = last.get();
			if (r.getRecordType() == RecordType.CLOCK_IN) {
				return ClockState.CLOCKED_IN;
			}
			if (r.getWorkDate().equals(today)) {
				return ClockState.DONE;
			}
		}
		return ClockState.NOT_CLOCKED_IN;
	}

	/** 出勤を記録する。 @throws IllegalStateException 今は出勤できない状態 */
	@Transactional
	public TimeRecord clockIn(Long employeeId, ClientInfo client) {
		Employee e = employee(employeeId);
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDate today = now.toLocalDate();
		if (!e.isEnabled() || !e.isEmployedOn(today)) {
			throw reject(e, AuditAction.CLOCK_IN, client, "在籍期間外のため出勤できません");
		}
		if (attendanceService.findByEmployeeAndDate(employeeId, today).map(x -> x.isPaidLeave()).orElse(false)) {
			throw reject(e, AuditAction.CLOCK_IN, client, "本日は有給のため出勤登録できません");
		}
		if (closingService.isClosed(java.time.YearMonth.from(today))) {
			throw reject(e, AuditAction.CLOCK_IN, client, "この月は締め済みのため出勤できません");
		}
		ClockState state = stateOf(timeRecordRepository.findFirstByEmployeeIdOrderByRecordedAtDescIdDesc(employeeId), today);
		if (state != ClockState.NOT_CLOCKED_IN) {
			throw reject(e, AuditAction.CLOCK_IN, client,
					state == ClockState.CLOCKED_IN ? "既に出勤済みです" : "本日の打刻は完了しています");
		}
		Optional<ShiftType> type = workShiftType(employeeId, today);
		Long shiftId = type.isPresent() ? shiftRepository.findByEmployeeIdAndWorkDate(employeeId, today)
				.map(Shift::getId).orElse(null) : null;
		TimeRecord saved = timeRecordRepository.save(new TimeRecord(employeeId, RecordType.CLOCK_IN, now, today, shiftId));
		attendanceService.openDraft(employeeId, today, shiftId, now);
		auditLogService.record(AuditAction.CLOCK_IN, AuditResult.SUCCESS, e.getEmployeeCode(), client,
				type.map(t -> "勤務日 " + today + " " + t.getName()).orElse("勤務日 " + today + " 予定外出勤"));
		return saved;
	}

	/** 退勤を記録する。夜勤は、日付が変わっても出勤日に紐づける。 @throws IllegalStateException 今は退勤できない状態 */
	@Transactional
	public TimeRecord clockOut(Long employeeId, ClientInfo client) {
		Employee e = employee(employeeId);
		LocalDateTime now = LocalDateTime.now(clock);
		Optional<TimeRecord> last = timeRecordRepository.findFirstByEmployeeIdOrderByRecordedAtDescIdDesc(employeeId);
		if (stateOf(last, now.toLocalDate()) != ClockState.CLOCKED_IN) {
			throw reject(e, AuditAction.CLOCK_OUT, client, "出勤の記録がないため退勤できません");
		}
		TimeRecord in = last.get();
		if (closingService.isClosed(java.time.YearMonth.from(in.getWorkDate()))) {
			throw reject(e, AuditAction.CLOCK_OUT, client, "この月は締め済みのため退勤できません。管理者に連絡してください");
		}
		TimeRecord saved = timeRecordRepository.save(
				new TimeRecord(employeeId, RecordType.CLOCK_OUT, now, in.getWorkDate(), in.getShiftId()));
		attendanceService.submit(employeeId, in.getWorkDate(), now);
		auditLogService.record(AuditAction.CLOCK_OUT, AuditResult.SUCCESS, e.getEmployeeCode(), client,
				"勤務日 " + in.getWorkDate());
		return saved;
	}

	private IllegalStateException reject(Employee e, AuditAction action, ClientInfo client, String message) {
		auditLogService.record(action, AuditResult.FAILURE, e.getEmployeeCode(), client, message);
		return new IllegalStateException(message);
	}

	private Employee employee(Long id) {
		return employeeRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("従業員が見つかりません"));
	}

	/** その日のシフトが「勤務」の勤務形態。休日・有給・未登録なら空(予定外出勤になる)。 */
	private Optional<ShiftType> workShiftType(Long employeeId, LocalDate date) {
		return shiftRepository.findByEmployeeIdAndWorkDate(employeeId, date)
				.flatMap(s -> shiftTypeRepository.findById(s.getShiftTypeId()))
				.filter(t -> t.getCategory() == ShiftCategory.WORK);
	}
}
