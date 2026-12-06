package shift.scheduling.shift_scheduling.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import shift.scheduling.shift_scheduling.report.MonthlyReportService.Row;
import shift.scheduling.shift_scheduling.report.MonthlyReportService.Summary;

/** 労務チェック(F15)の判定。上限ちょうどは要注意にしない(超えたときだけ)。 */
class LaborCheckTest {

	private static Row row(int overtimeMinutes) {
		return new Row(1L, "T1", "テスト", 20, 0, 0, 0, overtimeMinutes, 0, 0, 0);
	}

	@Test
	@DisplayName("時間外が上限を超えた人だけ要注意になる")
	void overLimit() {
		Row exact = row(45 * 60);
		Row over = row(45 * 60 + 1);
		Summary s = new Summary(YearMonth.of(2031, 3), List.of(row(0), exact, over), 0, 0, 0, 45 * 60);
		assertThat(s.overLimit(exact)).isFalse();
		assertThat(s.overLimit(over)).isTrue();
		assertThat(s.overLimitCount()).isEqualTo(1);
	}
}
