package shift.scheduling.shift_scheduling.report;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.attendance.AttendanceStatus;
import shift.scheduling.shift_scheduling.attendance.DailyAttendance;
import shift.scheduling.shift_scheduling.attendance.DailyAttendanceRepository;
import shift.scheduling.shift_scheduling.audit.AuditAction;
import shift.scheduling.shift_scheduling.audit.AuditLogService;
import shift.scheduling.shift_scheduling.audit.AuditResult;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.setting.SettingKey;
import shift.scheduling.shift_scheduling.setting.SettingService;
import shift.scheduling.shift_scheduling.shift.Shift;
import shift.scheduling.shift_scheduling.shift.ShiftRepository;
import shift.scheduling.shift_scheduling.shifttype.ShiftCategory;
import shift.scheduling.shift_scheduling.shifttype.ShiftType;
import shift.scheduling.shift_scheduling.shifttype.ShiftTypeRepository;

/**
 * 月次集計(F08)と給与連携CSV(F10)。集計するのは<strong>承認済み</strong>の日報だけ。
 * 法定休日は扱わない。
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MonthlyReportService {

	private static final String BOM = "﻿";

	private final DailyAttendanceRepository attendanceRepository;
	private final EmployeeRepository employeeRepository;
	private final ShiftRepository shiftRepository;
	private final ShiftTypeRepository shiftTypeRepository;
	private final SettingService settingService;
	private final AuditLogService auditLogService;
	private final Clock clock;

	/** 1従業員×1か月の集計。時間は分。 */
	public record Row(Long employeeId, String employeeCode, String employeeName, int workDays, int workMinutes,
			int scheduledMinutes, int legalOvertimeMinutes, int overtimeMinutes, int lateNightMinutes,
			int paidLeaveDays, int absentDays) {
	}

	/** 月の集計と、未承認の件数。 */
	public record Summary(YearMonth month, List<Row> rows, long draftCount, long pendingCount, long rejectedCount,
			int overtimeLimitMinutes) {

		/** 労務チェック(F15): 承認済みの時間外が月の上限を超えているか。 */
		public boolean overLimit(Row r) {
			return r.overtimeMinutes() > overtimeLimitMinutes;
		}

		/** 上限を超えた従業員の数。 */
		public long overLimitCount() {
			return rows.stream().filter(this::overLimit).count();
		}

		/** 承認済みでない日報の件数(未確定・承認待ち・差戻し)。 */
		public long unapprovedCount() {
			return draftCount + pendingCount + rejectedCount;
		}
	}

	public Summary summary(YearMonth month) {
		LocalDate from = month.atDay(1);
		LocalDate to = month.atEndOfMonth();
		List<DailyAttendance> attendances = attendanceRepository.findByWorkDateBetweenOrderByWorkDateAscEmployeeIdAsc(from, to);
		return new Summary(month, rows(month, attendances, null), count(attendances, AttendanceStatus.DRAFT),
				count(attendances, AttendanceStatus.PENDING), count(attendances, AttendanceStatus.REJECTED), overtimeLimitMinutes());
	}

	/** 本人の1か月分(1行)と、本人の未承認の件数。 */
	public Summary summaryOf(YearMonth month, Long employeeId) {
		List<DailyAttendance> attendances = attendanceRepository.findByEmployeeIdAndWorkDateBetweenOrderByWorkDateDesc(
				employeeId, month.atDay(1), month.atEndOfMonth());
		return new Summary(month, rows(month, attendances, employeeId), count(attendances, AttendanceStatus.DRAFT),
				count(attendances, AttendanceStatus.PENDING), count(attendances, AttendanceStatus.REJECTED), overtimeLimitMinutes());
	}

	private int overtimeLimitMinutes() {
		return settingService.getInt(SettingKey.LABOR_OVERTIME_LIMIT_HOURS) * 60;
	}

	private static long count(List<DailyAttendance> list, AttendanceStatus status) {
		return list.stream().filter(a -> a.getStatus() == status).count();
	}

	/** onlyEmployeeId が null なら、月に在籍していた全員。 */
	private List<Row> rows(YearMonth month, List<DailyAttendance> attendances, Long onlyEmployeeId) {
		LocalDate from = month.atDay(1);
		LocalDate to = month.atEndOfMonth();
		List<Employee> employees = employeeRepository.findAll().stream()
				.filter(e -> onlyEmployeeId == null || e.getId().equals(onlyEmployeeId))
				.filter(e -> !e.getHireDate().isAfter(to) && (e.getRetireDate() == null || !e.getRetireDate().isBefore(from)))
				.sorted(Comparator.comparingInt(Employee::getDisplayOrder).thenComparing(Employee::getEmployeeCode))
				.toList();

		Map<Long, ShiftType> types = shiftTypeRepository.findAll().stream()
				.collect(Collectors.toMap(ShiftType::getId, Function.identity()));
		List<Shift> shifts = shiftRepository.findByWorkDateBetween(from, to);
		Map<Long, Set<LocalDate>> attended = new java.util.HashMap<>();
		for (DailyAttendance a : attendances) {
			attended.computeIfAbsent(a.getEmployeeId(), k -> new HashSet<>()).add(a.getWorkDate());
		}
		LocalDate today = LocalDate.now(clock);

		List<Row> rows = new ArrayList<>();
		for (Employee e : employees) {
			int days = 0, work = 0, scheduled = 0, legal = 0, over = 0, night = 0;
			for (DailyAttendance a : attendances) {
				if (!a.getEmployeeId().equals(e.getId()) || a.getStatus() != AttendanceStatus.APPROVED || a.isPaidLeave()) {
					continue;
				}
				days++;
				work += nz(a.getWorkMinutes());
				scheduled += nz(a.getScheduledMinutes());
				legal += nz(a.getLegalOvertimeMinutes());
				over += nz(a.getOvertimeMinutes());
				night += nz(a.getLateNightMinutes());
			}
			int paid = 0, absent = 0;
			Set<LocalDate> worked = attended.getOrDefault(e.getId(), Set.of());
			for (Shift s : shifts) {
				ShiftType t = types.get(s.getShiftTypeId());
				if (!s.getEmployeeId().equals(e.getId()) || t == null) {
					continue;
				}
				if (t.getCategory() == ShiftCategory.PAID_LEAVE) {
					paid++;
				} else if (t.getCategory() == ShiftCategory.WORK && s.getWorkDate().isBefore(today)
						&& !worked.contains(s.getWorkDate())) {
					// 勤務の予定があったのに、その日の日報が1件もない(今日より前)
					absent++;
				}
			}
			rows.add(new Row(e.getId(), e.getEmployeeCode(), e.getName(), days, work, scheduled, legal, over, night,
					paid, absent));
		}
		return rows;
	}

	private static int nz(Integer v) {
		return v == null ? 0 : v;
	}

	// ---- CSV ----

	/**
	 * 給与連携CSVを作る(UTF-8、BOM付き)。承認待ちが残る月は出力しない(設定 csv.allow_with_pending で変更可)。
	 * 成功も拒否も監査ログに残す。
	 */
	@Transactional
	public byte[] exportCsv(YearMonth month, Employee actor, ClientInfo client) {
		Summary s = summary(month);
		boolean allow = Boolean.parseBoolean(settingService.getString(SettingKey.CSV_ALLOW_WITH_PENDING));
		if (s.pendingCount() > 0 && !allow) {
			String msg = "承認待ちが" + s.pendingCount() + "件残っているため、CSVを出力できません";
			auditLogService.record(AuditAction.CSV_EXPORT, AuditResult.FAILURE, actor.getEmployeeCode(), client,
					"対象月 " + month + " " + msg);
			throw new IllegalStateException(msg);
		}
		byte[] bytes = toCsv(s, CsvProfile.of(settingService.getString(SettingKey.CSV_PROFILE)));
		auditLogService.record(AuditAction.CSV_EXPORT, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
				"対象月 " + month + " " + s.rows().size() + "行");
		return bytes;
	}

	static byte[] toCsv(Summary s, CsvProfile profile) {
		StringBuilder sb = new StringBuilder(BOM);
		sb.append(String.join(",", profile.headers())).append("\r\n");
		String start = s.month().atDay(1).toString();
		String end = s.month().atEndOfMonth().toString();
		for (Row r : s.rows()) {
			sb.append(String.join(",", List.of(cell(r.employeeCode()), cell(r.employeeName()), start, end,
					String.valueOf(r.workDays()), String.valueOf(r.workMinutes()),
					String.valueOf(r.legalOvertimeMinutes()), String.valueOf(r.overtimeMinutes()),
					String.valueOf(r.lateNightMinutes()), String.valueOf(r.paidLeaveDays()),
					String.valueOf(r.absentDays())))).append("\r\n");
		}
		return sb.toString().getBytes(StandardCharsets.UTF_8);
	}

	/** カンマ・引用符・改行を含む値は引用符で囲む。表計算ソフトで式として実行されないよう、先頭の = + - @ は無害化する。 */
	static String cell(String value) {
		String v = value == null ? "" : value;
		if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
			v = "'" + v;
		}
		if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
			v = "\"" + v.replace("\"", "\"\"") + "\"";
		}
		return v;
	}
}
