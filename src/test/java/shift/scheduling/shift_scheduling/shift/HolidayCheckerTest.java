package shift.scheduling.shift_scheduling.shift;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.Role;
import shift.scheduling.shift_scheduling.shifttype.ShiftCategory;

/** 休日チェックの境界テスト。2026年12月は 12/1(火)始まりで、週は 11/30〜12/6 … 12/28〜1/3 の5つ。 */
class HolidayCheckerTest {

	private static final YearMonth DEC = YearMonth.of(2026, 12);
	private final HolidayChecker checker = new HolidayChecker();

	private static Employee employee(long id, LocalDate hire, LocalDate retire) {
		Employee e = new Employee("E" + id, "従業員" + id, "h", Role.STAFF, hire, 1, LocalDateTime.now());
		ReflectionTestUtils.setField(e, "id", id);
		e.updateProfile(e.getName(), Role.STAFF, hire, retire, 1, LocalDateTime.now());
		return e;
	}

	private static Map<Long, Map<LocalDate, ShiftCategory>> shifts(long id, Object... pairs) {
		Map<LocalDate, ShiftCategory> m = new HashMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			m.put((LocalDate) pairs[i], (ShiftCategory) pairs[i + 1]);
		}
		return Map.of(id, m);
	}

	private static LocalDate d(int m, int day) {
		return LocalDate.of(m == 1 ? 2027 : 2026, m, day);
	}

	@Test
	@DisplayName("週の範囲は月曜始まりで、月をまたぐ週を含む")
	void weekRange() {
		assertThat(HolidayChecker.firstWeekStart(DEC)).isEqualTo(d(11, 30));
		assertThat(HolidayChecker.lastWeekEnd(DEC)).isEqualTo(d(1, 3));
	}

	@Test
	@DisplayName("未入力のままなら、全5週が警告になる")
	void emptyShiftsWarnAllWeeks() {
		Employee e = employee(1, LocalDate.of(2026, 4, 1), null);
		List<HolidayChecker.Warning> w = checker.check(DEC, List.of(e), Map.of());
		assertThat(w).hasSize(5);
		assertThat(w.get(0).message()).isEqualTo("従業員1さん:11/30〜12/6 の週に休日がありません");
		assertThat(w.get(4).message()).isEqualTo("従業員1さん:12/28〜1/3 の週に休日がありません");
	}

	@Test
	@DisplayName("各週に休日があれば警告なし")
	void dayOffEveryWeek() {
		Employee e = employee(1, LocalDate.of(2026, 4, 1), null);
		var s = shifts(1, d(12, 2), ShiftCategory.DAY_OFF, d(12, 9), ShiftCategory.DAY_OFF,
				d(12, 16), ShiftCategory.DAY_OFF, d(12, 23), ShiftCategory.DAY_OFF, d(12, 30), ShiftCategory.DAY_OFF);
		assertThat(checker.check(DEC, List.of(e), s)).isEmpty();
	}

	@Test
	@DisplayName("有給は休日に数えない")
	void paidLeaveIsNotDayOff() {
		Employee e = employee(1, LocalDate.of(2026, 4, 1), null);
		var s = shifts(1, d(12, 2), ShiftCategory.PAID_LEAVE, d(12, 9), ShiftCategory.DAY_OFF,
				d(12, 16), ShiftCategory.DAY_OFF, d(12, 23), ShiftCategory.DAY_OFF, d(12, 30), ShiftCategory.DAY_OFF);
		List<HolidayChecker.Warning> w = checker.check(DEC, List.of(e), s);
		assertThat(w).hasSize(1);
		assertThat(w.get(0).weekStart()).isEqualTo(d(11, 30));
	}

	@Test
	@DisplayName("勤務の日だけでは休日に数えない")
	void workIsNotDayOff() {
		Employee e = employee(1, LocalDate.of(2026, 4, 1), null);
		var s = shifts(1, d(12, 2), ShiftCategory.WORK);
		assertThat(checker.check(DEC, List.of(e), s)).hasSize(5);
	}

	@Test
	@DisplayName("月をまたぐ週は、前月・翌月側の休日も数える")
	void monthCrossingWeek() {
		Employee e = employee(1, LocalDate.of(2026, 4, 1), null);
		var s = shifts(1, d(11, 30), ShiftCategory.DAY_OFF, d(12, 9), ShiftCategory.DAY_OFF,
				d(12, 16), ShiftCategory.DAY_OFF, d(12, 23), ShiftCategory.DAY_OFF, d(1, 2), ShiftCategory.DAY_OFF);
		assertThat(checker.check(DEC, List.of(e), s)).isEmpty();
	}

	@Test
	@DisplayName("入社前の週は判定せず、入社した週は在籍日だけで判定する")
	void hireDateBoundary() {
		// 12/8(火)入社: 11/30週は対象外、12/7週は在籍日(12/8〜)で判定
		Employee e = employee(1, LocalDate.of(2026, 12, 8), null);
		List<HolidayChecker.Warning> w = checker.check(DEC, List.of(e), Map.of());
		assertThat(w).hasSize(4);
		assertThat(w.get(0).weekStart()).isEqualTo(d(12, 7));
		// 入社前の日に休日があっても、在籍日に休日が無ければ警告
		var s = shifts(1, d(12, 7), ShiftCategory.DAY_OFF);
		assertThat(checker.check(DEC, List.of(e), s)).hasSize(4);
	}

	@Test
	@DisplayName("退職日の後の週は判定せず、退職日を含む週は判定する")
	void retireDateBoundary() {
		// 12/20(日)退職: 12/14週まで対象、12/21週以降は対象外
		Employee e = employee(1, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 12, 20));
		List<HolidayChecker.Warning> w = checker.check(DEC, List.of(e), Map.of());
		assertThat(w).extracting(HolidayChecker.Warning::weekStart)
				.containsExactly(d(11, 30), d(12, 7), d(12, 14));
	}
}
