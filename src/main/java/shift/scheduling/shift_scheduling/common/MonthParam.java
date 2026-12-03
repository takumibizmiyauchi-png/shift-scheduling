package shift.scheduling.shift_scheduling.common;

import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/** 画面の `month=YYYY-MM` パラメータの読み取り。空や不正な値は当月にする。 */
public final class MonthParam {

	private MonthParam() {
	}

	public static YearMonth parse(String month, Clock clock) {
		try {
			return month == null || month.isBlank() ? YearMonth.now(clock) : YearMonth.parse(month);
		} catch (DateTimeParseException e) {
			return YearMonth.now(clock);
		}
	}
}
