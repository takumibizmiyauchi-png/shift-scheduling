package shift.scheduling.shift_scheduling.leave;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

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
import shift.scheduling.shift_scheduling.employee.Role;
import shift.scheduling.shift_scheduling.report.MonthlyClosingService;
import shift.scheduling.shift_scheduling.shift.Shift;
import shift.scheduling.shift_scheduling.shift.ShiftRepository;
import shift.scheduling.shift_scheduling.shift.ShiftService;
import shift.scheduling.shift_scheduling.shifttype.ShiftCategory;
import shift.scheduling.shift_scheduling.shifttype.ShiftType;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeRepository;

/**
 * 有給申請と承認(F11)。承認すると、その日のシフトを「有給」にし、承認済みの日報を自動作成する。
 * 午前・午後の区別はシフト上は持たない(1日として数える)。
 */
@Service
@RequiredArgsConstructor
public class LeaveService {

	public static final int MAX_DAYS = 31;
	public static final int MAX_TEXT = 500;

	private final LeaveRequestRepository repository;
	private final EmployeeRepository employeeRepository;
	private final ShiftRepository shiftRepository;
	private final ShiftTypeRepository shiftTypeRepository;
	private final ShiftService shiftService;
	private final AttendanceService attendanceService;
	private final MonthlyClosingService closingService;
	private final AuditLogService auditLogService;
	private final Clock clock;

	public record View(LeaveRequest request, String employeeCode, String employeeName) {
	}

	/** 申請する。 @throws IllegalArgumentException 入力が不正 */
	@Transactional
	public LeaveRequest apply(Long employeeId, LocalDate start, LocalDate end, LeaveType type, String comment) {
		if (start == null || end == null || type == null) {
			throw new IllegalArgumentException("日付と種別を入力してください");
		}
		if (end.isBefore(start)) {
			throw new IllegalArgumentException("終了日は開始日以降にしてください");
		}
		if (type != LeaveType.FULL && !start.equals(end)) {
			throw new IllegalArgumentException("午前・午後の有給は1日だけ申請できます");
		}
		if (start.datesUntil(end.plusDays(1)).count() > MAX_DAYS) {
			throw new IllegalArgumentException("一度に申請できるのは" + MAX_DAYS + "日までです");
		}
		String text = comment == null ? "" : comment.trim();
		if (text.length() > MAX_TEXT) {
			throw new IllegalArgumentException("理由は" + MAX_TEXT + "文字以内にしてください");
		}
		Employee e = employeeRepository.findById(employeeId)
				.orElseThrow(() -> new IllegalArgumentException("従業員が見つかりません"));
		if (!e.isEmployedOn(start) || !e.isEmployedOn(end)) {
			throw new IllegalArgumentException("在籍期間外の日は申請できません");
		}
		if (!repository.findByEmployeeIdAndStatusInAndStartDateLessThanEqualAndEndDateGreaterThanEqual(employeeId,
				List.of(LeaveStatus.PENDING, LeaveStatus.APPROVED), end, start).isEmpty()) {
			throw new IllegalArgumentException("その期間には、承認待ちまたは承認済みの申請が既にあります");
		}
		return repository.save(new LeaveRequest(employeeId, start, end, type, text.isEmpty() ? null : text,
				LocalDateTime.now(clock)));
	}

	@Transactional(readOnly = true)
	public List<View> mine(Long employeeId) {
		return views(repository.findByEmployeeIdOrderByStartDateDescIdDesc(employeeId));
	}

	@Transactional(readOnly = true)
	public List<View> all() {
		return views(repository.findAllByOrderByIdDesc());
	}

	@Transactional(readOnly = true)
	public long pendingCount() {
		return repository.countByStatus(LeaveStatus.PENDING);
	}

	private List<View> views(List<LeaveRequest> list) {
		Map<Long, Employee> emps = employeeRepository
				.findAllById(list.stream().map(LeaveRequest::getEmployeeId).collect(Collectors.toSet())).stream()
				.collect(Collectors.toMap(Employee::getId, Function.identity()));
		return list.stream().map(r -> {
			Employee e = emps.get(r.getEmployeeId());
			return new View(r, e == null ? "?" : e.getEmployeeCode(), e == null ? "不明" : e.getName());
		}).toList();
	}

	/**
	 * 承認する。対象の日のシフトを「有給」にし、承認済みの日報を作る。在籍期間外の日は飛ばす。
	 * 管理者が2人以上いるときは、自分の申請は承認できない。
	 */
	@Transactional
	public void approve(Long id, Employee actor, ClientInfo client) {
		LeaveRequest r = find(id);
		if (r.getEmployeeId().equals(actor.getId()) && employeeRepository.countByRoleAndEnabledTrue(Role.ADMIN) > 1) {
			throw new IllegalStateException("自分の申請は、他の管理者が承認します");
		}
		Employee target = employeeRepository.findById(r.getEmployeeId()).orElseThrow();
		ShiftType leaveType = shiftTypeRepository.findAllByActiveTrueOrderByDisplayOrderAscIdAsc().stream()
				.filter(t -> t.getCategory() == ShiftCategory.PAID_LEAVE).findFirst()
				.orElseThrow(() -> new IllegalStateException("有効な「有給」の勤務形態がありません。勤務形態管理で追加してください"));

		List<LocalDate> days = new ArrayList<>();
		for (LocalDate d = r.getStartDate(); !d.isAfter(r.getEndDate()); d = d.plusDays(1)) {
			if (!target.isEmployedOn(d)) {
				continue;
			}
			closingService.requireOpen(d);
			if (attendanceService.findByEmployeeAndDate(target.getId(), d).isPresent()) {
				throw new IllegalStateException(d + " には既に日報があるため承認できません。先に日報を整理してください");
			}
			days.add(d);
		}
		if (days.isEmpty()) {
			throw new IllegalStateException("有給にできる日がありません(在籍期間外)");
		}
		r.approve(actor.getId(), LocalDateTime.now(clock));
		for (LocalDate d : days) {
			shiftService.change(target.getId(), d, leaveType.getId(), actor, client);
			Long shiftId = shiftRepository.findByEmployeeIdAndWorkDate(target.getId(), d).map(Shift::getId).orElse(null);
			attendanceService.createPaidLeave(target.getId(), d, shiftId, leaveType.getName(), actor);
		}
		auditLogService.record(AuditAction.LEAVE_APPROVE, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
				"%s %s〜%s %s %d日".formatted(target.getEmployeeCode(), r.getStartDate(), r.getEndDate(),
						r.getLeaveType().getLabel(), days.size()));
	}

	/** 理由を付けて却下する。 */
	@Transactional
	public void reject(Long id, String reason, Employee actor, ClientInfo client) {
		String text = reason == null ? "" : reason.trim();
		if (text.isEmpty()) {
			throw new IllegalArgumentException("却下の理由を入力してください");
		}
		if (text.length() > MAX_TEXT) {
			throw new IllegalArgumentException("理由は" + MAX_TEXT + "文字以内にしてください");
		}
		LeaveRequest r = find(id);
		r.reject(text, actor.getId(), LocalDateTime.now(clock));
		String code = employeeRepository.findById(r.getEmployeeId()).map(Employee::getEmployeeCode).orElse("?");
		auditLogService.record(AuditAction.LEAVE_REJECT, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
				"%s %s〜%s 理由: %s".formatted(code, r.getStartDate(), r.getEndDate(), text));
	}

	private LeaveRequest find(Long id) {
		return repository.findById(id).orElseThrow(() -> new IllegalArgumentException("申請が見つかりません"));
	}
}
