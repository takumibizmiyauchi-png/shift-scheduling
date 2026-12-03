package shift.scheduling.shift_scheduling.shift;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.shifttype.ShiftCategory;

/**
 * シフト確定時の休日チェック。
 * 週(月曜始まり)ごとに、種類が「休日」のシフトが1日以上あるかを従業員ごとに確認する。
 * 有給と未入力の日は休日に数えない。在籍期間外の日は判定に含めない。
 * 月をまたぐ週は、前後の月の日も含めて判定する(呼び出し側がその分のシフトを渡す)。
 */
@Component
public class HolidayChecker {

	/** 休日が足りない週。 */
	public record Warning(Long employeeId, String employeeName, LocalDate weekStart, LocalDate weekEnd) {

		public String message() {
			return "%sさん:%d/%d〜%d/%d の週に休日がありません".formatted(employeeName,
					weekStart.getMonthValue(), weekStart.getDayOfMonth(),
					weekEnd.getMonthValue(), weekEnd.getDayOfMonth());
		}
	}

	/** 対象月に1日でもかかる週の、月曜日(最初)から日曜日(最後)までの範囲。 */
	public static LocalDate firstWeekStart(YearMonth month) {
		return month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
	}

	public static LocalDate lastWeekEnd(YearMonth month) {
		return month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
	}

	/**
	 * @param categories 従業員ID → 日付 → シフトの種類(未入力の日は含めない)
	 */
	public List<Warning> check(YearMonth month, List<Employee> employees,
			Map<Long, Map<LocalDate, ShiftCategory>> categories) {
		List<Warning> warnings = new ArrayList<>();
		LocalDate last = lastWeekEnd(month);
		for (Employee e : employees) {
			Map<LocalDate, ShiftCategory> byDate = categories.getOrDefault(e.getId(), Map.of());
			for (LocalDate start = firstWeekStart(month); start.isBefore(last); start = start.plusDays(7)) {
				boolean employedAnyDay = false;
				boolean hasDayOff = false;
				for (int i = 0; i < 7; i++) {
					LocalDate d = start.plusDays(i);
					if (!e.isEmployedOn(d)) {
						continue;
					}
					employedAnyDay = true;
					if (byDate.get(d) == ShiftCategory.DAY_OFF) {
						hasDayOff = true;
					}
				}
				if (employedAnyDay && !hasDayOff) {
					warnings.add(new Warning(e.getId(), e.getName(), start, start.plusDays(6)));
				}
			}
		}
		return warnings;
	}
}
