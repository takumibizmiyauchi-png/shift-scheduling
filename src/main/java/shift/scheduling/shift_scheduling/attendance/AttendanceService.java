package shift.scheduling.shift_scheduling.attendance;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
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
import shift.scheduling.shift_scheduling.employee.Role;
import shift.scheduling.shift_scheduling.report.MonthlyClosingService;
import shift.scheduling.shift_scheduling.setting.SettingService;
import shift.scheduling.shift_scheduling.shift.ShiftRepository;
import shift.scheduling.shift_scheduling.timerecord.RecordType;
import shift.scheduling.shift_scheduling.timerecord.TimeRecord;
import shift.scheduling.shift_scheduling.timerecord.TimeRecordRepository;
import shift.scheduling.shift_scheduling.shifttype.ShiftType;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeRepository;

/** 勤務日報の作成(退勤時)と、承認・差戻し・承認取消・再提出(F07)。 */
@Service
@RequiredArgsConstructor
public class AttendanceService {

	public static final int MAX_TEXT = 500;

	private final DailyAttendanceRepository repository;
	private final ShiftRepository shiftRepository;
	private final ShiftTypeRepository shiftTypeRepository;
	private final EmployeeRepository employeeRepository;
	private final SettingService settingService;
	private final MonthlyClosingService closingService;
	private final TimeRecordRepository timeRecordRepository;
	private final TimeRecordEditRepository editRepository;
	private final AuditLogService auditLogService;
	private final Clock clock;

	/** 一覧・詳細に出す1件分。warnings は保存済みの警告に、表示時にだけ分かる警告(退勤漏れ)を足したもの。 */
	public record View(DailyAttendance attendance, String employeeCode, String employeeName,
			List<AttendanceWarning> warnings) {

		public boolean hasWarnings() {
			return !warnings.isEmpty();
		}
	}

	/** 出勤の打刻で、未確定の日報を作る。 */
	@Transactional
	public DailyAttendance openDraft(Long employeeId, LocalDate workDate, Long shiftId, LocalDateTime clockIn) {
		closingService.requireOpen(workDate);
		return repository.save(DailyAttendance.draft(employeeId, workDate, shiftId, clockIn));
	}

	/** 退勤の打刻で、勤務時間を計算して「承認待ち」にする。 */
	@Transactional
	public DailyAttendance submit(Long employeeId, LocalDate workDate, LocalDateTime clockOut) {
		DailyAttendance a = repository.findByEmployeeIdAndWorkDate(employeeId, workDate)
				.orElseThrow(() -> new IllegalStateException("出勤の日報が見つかりません"));
		closingService.requireOpen(a.getWorkDate());
		ShiftType type = lookupType(a);
		WorkTimeCalculator.Schedule schedule = scheduleOf(type);
		WorkTimeCalculator.Result result = WorkTimeCalculator.calculate(workDate, a.getClockInAt(), clockOut, schedule);
		List<AttendanceWarning> warnings = evaluate(a, a.getClockInAt(), clockOut, schedule, result);
		a.submit(clockOut, schedule, type == null ? null : type.getName(), result, warnings);
		return a;
	}

	private ShiftType lookupType(DailyAttendance a) {
		return a.getShiftId() == null ? null : shiftRepository.findById(a.getShiftId())
				.flatMap(sh -> shiftTypeRepository.findById(sh.getShiftTypeId())).orElse(null);
	}

	private static WorkTimeCalculator.Schedule scheduleOf(ShiftType type) {
		return type == null || type.getStartTime() == null ? null
				: new WorkTimeCalculator.Schedule(type.getStartTime(), type.getEndTime(), type.getBreakMinutes());
	}

	/** 警告を判定する(予定外出勤・予定との差・休憩の不足・二重出勤)。 */
	private List<AttendanceWarning> evaluate(DailyAttendance a, LocalDateTime in, LocalDateTime out,
			WorkTimeCalculator.Schedule schedule, WorkTimeCalculator.Result result) {
		List<AttendanceWarning> warnings = new ArrayList<>();
		if (schedule == null) {
			warnings.add(AttendanceWarning.UNSCHEDULED);
		}
		if (WorkTimeCalculator.largeDifference(a.getWorkDate(), in, out, schedule, settingService.scheduleDiffMinutes())) {
			warnings.add(AttendanceWarning.SCHEDULE_DIFF);
		}
		if (WorkTimeCalculator.breakShort(result.grossMinutes(), result.breakMinutes())) {
			warnings.add(AttendanceWarning.BREAK_SHORT);
		}
		if (overlapsOther(a, in, out)) {
			warnings.add(AttendanceWarning.DOUBLE_ATTENDANCE);
		}
		return warnings;
	}

	/** 同じ従業員の前後の日の日報と、出勤〜退勤の時間が重なっているか。 */
	private boolean overlapsOther(DailyAttendance a, LocalDateTime clockIn, LocalDateTime clockOut) {
		return repository.findByEmployeeIdAndWorkDateBetweenOrderByWorkDateDesc(a.getEmployeeId(),
				a.getWorkDate().minusDays(1), a.getWorkDate().plusDays(1)).stream()
				.filter(o -> !o.getId().equals(a.getId()) && o.getClockInAt() != null && o.getClockOutAt() != null)
				.anyMatch(o -> o.getClockInAt().isBefore(clockOut) && clockIn.isBefore(o.getClockOutAt()));
	}

	// ---- 検索 ----

	@Transactional(readOnly = true)
	public List<View> findMonth(YearMonth month, AttendanceStatus status) {
		List<DailyAttendance> list = repository.findByWorkDateBetweenOrderByWorkDateAscEmployeeIdAsc(
				month.atDay(1), month.atEndOfMonth());
		return views(list.stream().filter(a -> status == null || a.getStatus() == status).toList());
	}

	@Transactional(readOnly = true)
	public List<View> findMine(Long employeeId, YearMonth month) {
		return views(repository.findByEmployeeIdAndWorkDateBetweenOrderByWorkDateDesc(employeeId,
				month.atDay(1), month.atEndOfMonth()));
	}

	@Transactional(readOnly = true)
	public View get(Long id) {
		DailyAttendance a = repository.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("日報が見つかりません"));
		return views(List.of(a)).get(0);
	}

	@Transactional(readOnly = true)
	public long pendingCount() {
		return repository.countByStatus(AttendanceStatus.PENDING);
	}

	@Transactional(readOnly = true)
	public long rejectedCount(Long employeeId) {
		return repository.countByEmployeeIdAndStatus(employeeId, AttendanceStatus.REJECTED);
	}

	private List<View> views(Collection<DailyAttendance> list) {
		Map<Long, Employee> employees = employeeRepository.findAllById(
				list.stream().map(DailyAttendance::getEmployeeId).collect(Collectors.toSet())).stream()
				.collect(Collectors.toMap(Employee::getId, Function.identity()));
		return list.stream().map(a -> {
			Employee e = employees.get(a.getEmployeeId());
			List<AttendanceWarning> w = new ArrayList<>(a.warningList());
			// 退勤が無いまま、勤務日の翌日の正午を過ぎた日報(夜勤の翌朝までは除く)
			if (a.getStatus() == AttendanceStatus.DRAFT && a.getClockOutAt() == null
					&& LocalDateTime.now(clock).isAfter(a.getWorkDate().plusDays(1).atTime(12, 0))) {
				w.add(AttendanceWarning.MISSING_CLOCK_OUT);
			}
			return new View(a, e == null ? "?" : e.getEmployeeCode(), e == null ? "不明" : e.getName(), w);
		}).sorted(Comparator.comparing((View v) -> v.attendance().getWorkDate())
				.thenComparing(v -> v.employeeCode())).toList();
	}

	// ---- 承認 ----

	/** 承認する。管理者が複数いる場合、自分の日報は承認できない。 */
	@Transactional
	public void approve(Long id, Employee actor, ClientInfo client) {
		DailyAttendance a = find(id);
		checkNotSelf(a, actor);
		a.approve(actor.getId(), LocalDateTime.now(clock));
		auditLogService.record(AuditAction.APPROVE, AuditResult.SUCCESS, actor.getEmployeeCode(), client, describe(a));
	}

	/**
	 * 警告の無い承認待ちの日報をまとめて承認する。警告のあるもの・承認待ちでないもの・自分の日報(管理者が複数の場合)は
	 * 対象外として数えるだけで、承認しない。
	 */
	@Transactional
	public BulkResult bulkApprove(Collection<Long> ids, Employee actor, ClientInfo client) {
		int approved = 0;
		int skipped = 0;
		for (View v : views(repository.findAllById(ids))) {
			DailyAttendance a = v.attendance();
			if (a.getStatus() != AttendanceStatus.PENDING || v.hasWarnings() || isSelfBlocked(a, actor)
					|| closingService.isClosed(YearMonth.from(a.getWorkDate()))) {
				skipped++;
				continue;
			}
			a.approve(actor.getId(), LocalDateTime.now(clock));
			auditLogService.record(AuditAction.APPROVE, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
					"一括承認 " + describe(a));
			approved++;
		}
		return new BulkResult(approved, skipped);
	}

	public record BulkResult(int approved, int skipped) {
	}

	/** 理由を付けて差し戻す。 */
	@Transactional
	public void reject(Long id, String reason, Employee actor, ClientInfo client) {
		String text = requireText(reason, "差戻しの理由を入力してください");
		DailyAttendance a = find(id);
		a.reject(text, LocalDateTime.now(clock));
		auditLogService.record(AuditAction.REJECT, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
				describe(a) + " 理由: " + text);
	}

	/** 承認を取り消して承認待ちに戻す(修正して再承認するため)。 */
	@Transactional
	public void cancelApproval(Long id, Employee actor, ClientInfo client) {
		DailyAttendance a = find(id);
		a.cancelApproval(LocalDateTime.now(clock));
		auditLogService.record(AuditAction.CANCEL_APPROVAL, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
				describe(a));
	}

	/** 差戻された日報を、コメントを付けて再提出する(本人のみ)。 */
	@Transactional
	public void resubmit(Long id, Long employeeId, String comment) {
		String text = requireText(comment, "再提出のコメントを入力してください");
		DailyAttendance a = find(id);
		if (!a.getEmployeeId().equals(employeeId)) {
			throw new IllegalArgumentException("自分の日報ではありません");
		}
		a.resubmit(text, LocalDateTime.now(clock));
	}

	/** 変更の対象にする日報。締め済みの月のものは変更できない。 */
	// ---- 打刻修正(F13) ----

	/**
	 * 管理者が出勤・退勤の時刻を修正する。元の打刻は残し、修正前後・理由・修正者・日時を履歴に追記する。
	 * 退勤の打刻漏れ(未確定)に退勤を足す場合は、退勤の打刻も追記して「出勤済み」のままにならないようにする。
	 * 修正後は承認待ちに戻り、再承認が必要。
	 */
	@Transactional
	public void editTimes(Long id, LocalDateTime in, LocalDateTime out, String reason, Employee actor, ClientInfo client) {
		String text = requireText(reason, "修正の理由を入力してください");
		if (in == null || out == null) {
			throw new IllegalArgumentException("出勤と退勤の時刻を入力してください");
		}
		if (!out.isAfter(in)) {
			throw new IllegalArgumentException("退勤は出勤より後の時刻にしてください");
		}
		if (java.time.Duration.between(in, out).toHours() >= 24) {
			throw new IllegalArgumentException("出勤から退勤までは24時間未満にしてください");
		}
		DailyAttendance a = find(id);
		if (!in.toLocalDate().equals(a.getWorkDate())) {
			throw new IllegalArgumentException("出勤は勤務日(" + a.getWorkDate() + ")の日付にしてください");
		}
		if (a.isPaidLeave()) {
			throw new IllegalStateException("有給の日報は修正できません");
		}
		if (a.getStatus() == AttendanceStatus.APPROVED) {
			throw new IllegalStateException("承認済みの日報は、承認取消をしてから修正してください");
		}
		LocalDateTime beforeIn = a.getClockInAt();
		LocalDateTime beforeOut = a.getClockOutAt();
		if (in.equals(beforeIn) && out.equals(beforeOut)) {
			throw new IllegalArgumentException("時刻が変更されていません");
		}
		ShiftType type = lookupType(a);
		WorkTimeCalculator.Schedule schedule = a.getSnapshotStartTime() != null
				? new WorkTimeCalculator.Schedule(a.getSnapshotStartTime(), a.getSnapshotEndTime(), a.getSnapshotBreakMinutes())
				: scheduleOf(type);
		WorkTimeCalculator.Result result = WorkTimeCalculator.calculate(a.getWorkDate(), in, out, schedule);
		List<AttendanceWarning> warnings = evaluate(a, in, out, schedule, result);
		LocalDateTime now = LocalDateTime.now(clock);
		a.correct(in, out, schedule, type == null ? null : type.getName(), result, warnings, now);
		if (!in.equals(beforeIn)) {
			editRepository.save(new TimeRecordEdit(a.getId(), RecordType.CLOCK_IN, beforeIn, in, text, actor.getId(), now));
		}
		if (!out.equals(beforeOut)) {
			editRepository.save(new TimeRecordEdit(a.getId(), RecordType.CLOCK_OUT, beforeOut, out, text, actor.getId(), now));
		}
		if (beforeOut == null) {
			timeRecordRepository.save(new TimeRecord(a.getEmployeeId(), RecordType.CLOCK_OUT, out, a.getWorkDate(), a.getShiftId()));
		}
		auditLogService.record(AuditAction.TIME_RECORD_EDIT, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
				describe(a) + " 出勤 " + beforeIn + " → " + in + " / 退勤 " + beforeOut + " → " + out + " 理由: " + text);
	}

	@Transactional(readOnly = true)
	public List<TimeRecordEdit> edits(Long attendanceId) {
		return editRepository.findByDailyAttendanceIdOrderByIdAsc(attendanceId);
	}

	// ---- 有給(F11) ----

	/** 有給の承認で、承認済みの日報を自動作成する。その日に日報があれば作らない(呼び出し側で事前に確認する)。 */
	@Transactional
	public DailyAttendance createPaidLeave(Long employeeId, LocalDate date, Long shiftId, String shiftName,
			Employee approver) {
		closingService.requireOpen(date);
		if (repository.findByEmployeeIdAndWorkDate(employeeId, date).isPresent()) {
			throw new IllegalStateException(date + " には既に日報があります");
		}
		return repository.save(DailyAttendance.paidLeave(employeeId, date, shiftId, shiftName, approver.getId(),
				LocalDateTime.now(clock)));
	}

	private DailyAttendance find(Long id) {
		DailyAttendance a = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("日報が見つかりません"));
		closingService.requireOpen(a.getWorkDate());
		return a;
	}

	private String requireText(String text, String message) {
		String t = text == null ? "" : text.trim();
		if (t.isEmpty()) {
			throw new IllegalArgumentException(message);
		}
		if (t.length() > MAX_TEXT) {
			throw new IllegalArgumentException("入力は" + MAX_TEXT + "文字以内にしてください");
		}
		return t;
	}

	private void checkNotSelf(DailyAttendance a, Employee actor) {
		if (isSelfBlocked(a, actor)) {
			throw new IllegalStateException("自分の日報は、他の管理者が承認します");
		}
	}

	/** 管理者が2人以上いるとき、自分の日報は自分で承認できない。 */
	private boolean isSelfBlocked(DailyAttendance a, Employee actor) {
		return a.getEmployeeId().equals(actor.getId()) && employeeRepository.countByRoleAndEnabledTrue(Role.ADMIN) > 1;
	}

	private String describe(DailyAttendance a) {
		String code = employeeRepository.findById(a.getEmployeeId()).map(Employee::getEmployeeCode).orElse("?");
		return "%s %s".formatted(code, a.getWorkDate());
	}

	/** 在籍の確認などに使う、日報の存在確認。 */
	@Transactional(readOnly = true)
	public Optional<DailyAttendance> findByEmployeeAndDate(Long employeeId, LocalDate date) {
		return repository.findByEmployeeIdAndWorkDate(employeeId, date);
	}
}
