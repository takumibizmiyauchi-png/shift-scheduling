package shift.scheduling.shift_scheduling.report;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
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

/** 月次の締めと取消(F14)。締め中の月は、日報の変更・打刻を拒否する(呼び出し側が requireOpen を使う)。 */
@Service
@RequiredArgsConstructor
public class MonthlyClosingService {

	public static final int MAX_REASON = 500;

	private final MonthlyClosingRepository repository;
	private final EmployeeRepository employeeRepository;
	private final AuditLogService auditLogService;
	private final Clock clock;

	/** 画面に出す履歴1件。 */
	public record HistoryRow(MonthlyClosing closing, String closedByName, String reopenedByName) {
	}

	@Transactional(readOnly = true)
	public boolean isClosed(YearMonth month) {
		return repository.findFirstByTargetMonthAndReopenedAtIsNull(month.toString()).isPresent();
	}

	/** 締め済みの月の日付なら例外にする。 */
	@Transactional(readOnly = true)
	public void requireOpen(LocalDate date) {
		YearMonth month = YearMonth.from(date);
		if (isClosed(month)) {
			throw new IllegalStateException(month.getYear() + "年" + month.getMonthValue() + "月は締め済みのため、変更できません");
		}
	}

	@Transactional
	public void close(YearMonth month, Employee actor, ClientInfo client) {
		if (isClosed(month)) {
			throw new IllegalStateException("この月は既に締め済みです");
		}
		repository.save(new MonthlyClosing(month, actor.getId(), LocalDateTime.now(clock)));
		auditLogService.record(AuditAction.MONTHLY_CLOSE, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
				"対象月 " + month);
	}

	/** 締めを取り消す。理由は必須。記録は消さず、取消の情報を書き込む。 */
	@Transactional
	public void reopen(YearMonth month, String reason, Employee actor, ClientInfo client) {
		String text = reason == null ? "" : reason.trim();
		if (text.isEmpty()) {
			throw new IllegalArgumentException("取消の理由を入力してください");
		}
		if (text.length() > MAX_REASON) {
			throw new IllegalArgumentException("入力は" + MAX_REASON + "文字以内にしてください");
		}
		MonthlyClosing c = repository.findFirstByTargetMonthAndReopenedAtIsNull(month.toString())
				.orElseThrow(() -> new IllegalStateException("この月は締められていません"));
		c.reopen(actor.getId(), text, LocalDateTime.now(clock));
		auditLogService.record(AuditAction.MONTHLY_REOPEN, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
				"対象月 " + month + " 理由: " + text);
	}

	/** その月の締め・取消の履歴(新しい順)。 */
	@Transactional(readOnly = true)
	public List<HistoryRow> history(YearMonth month) {
		List<MonthlyClosing> list = repository.findByTargetMonthOrderByIdDesc(month.toString());
		Map<Long, String> names = employeeRepository.findAll().stream()
				.collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));
		Function<Long, String> name = id -> id == null ? "" : names.getOrDefault(id, "不明");
		return list.stream().map(c -> new HistoryRow(c, name.apply(c.getClosedBy()), name.apply(c.getReopenedBy())))
				.toList();
	}
}
