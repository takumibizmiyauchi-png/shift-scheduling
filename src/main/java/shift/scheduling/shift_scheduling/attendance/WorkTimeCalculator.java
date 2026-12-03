package shift.scheduling.shift_scheduling.attendance;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

/**
 * 勤務時間の計算(要件定義書 2.9)。画面や DB に依存しない純粋な計算。
 *
 * <ul>
 * <li>予定がある日: 打刻と予定の時間帯の重なり(共通部分)だけを数え、そこから休憩を引く。時間帯の外は数えない。</li>
 * <li>予定外出勤: 出勤から退勤までを数える。休憩は引かない(休憩の不足の警告が付く)。</li>
 * <li>休憩は、数えた時間を上限に引く。</li>
 * <li>深夜は 22:00〜翌5:00 との重なり。休憩は引かない(夜勤 20:00〜翌5:00 で 7時間)。</li>
 * <li>法定労働時間は 1日 8時間。時間外 = 8時間を超えた分、法定内残業 = 8時間以内で所定を超えた分。</li>
 * </ul>
 * 時刻は分未満を切り捨てる。夜勤は勤務開始日に紐づく。
 */
public final class WorkTimeCalculator {

	public static final int LEGAL_DAILY_MINUTES = 480;
	public static final LocalTime LATE_NIGHT_START = LocalTime.of(22, 0);
	public static final LocalTime LATE_NIGHT_END = LocalTime.of(5, 0);
	/** 休憩の法定の下限: 6時間超で45分、8時間超で60分。 */
	public static final int BREAK_OVER_6H = 45;
	public static final int BREAK_OVER_8H = 60;

	private WorkTimeCalculator() {
	}

	/** 予定(勤務形態の時間帯と休憩)。夜勤は終了が開始以下。 */
	public record Schedule(LocalTime start, LocalTime end, int breakMinutes) {

		LocalDateTime windowStart(LocalDate workDate) {
			return workDate.atTime(start);
		}

		LocalDateTime windowEnd(LocalDate workDate) {
			LocalDateTime e = workDate.atTime(end);
			return end.isAfter(start) ? e : e.plusDays(1);
		}
	}

	/** 計算結果(分)。workMinutes = scheduled + legalOvertime + overtime。 */
	public record Result(int grossMinutes, int breakMinutes, int workMinutes, int scheduledMinutes,
			int legalOvertimeMinutes, int overtimeMinutes, int lateNightMinutes) {
	}

	/**
	 * @param schedule 予定。予定外出勤なら null
	 */
	public static Result calculate(LocalDate workDate, LocalDateTime clockIn, LocalDateTime clockOut, Schedule schedule) {
		LocalDateTime in = clockIn.truncatedTo(ChronoUnit.MINUTES);
		LocalDateTime out = clockOut.truncatedTo(ChronoUnit.MINUTES);
		LocalDateTime from = in;
		LocalDateTime to = out;
		int scheduledNet = LEGAL_DAILY_MINUTES;
		int configuredBreak = 0;
		if (schedule != null) {
			LocalDateTime ws = schedule.windowStart(workDate);
			LocalDateTime we = schedule.windowEnd(workDate);
			from = max(in, ws);
			to = min(out, we);
			configuredBreak = schedule.breakMinutes();
			scheduledNet = Math.max(0, minutes(ws, we) - configuredBreak);
		}
		int gross = Math.max(0, minutes(from, to));
		int breakDeducted = schedule == null ? 0 : Math.min(configuredBreak, gross);
		int work = gross - breakDeducted;
		int lateNight = gross == 0 ? 0 : lateNightMinutes(workDate, from, to);
		int[] split = breakdown(work, scheduledNet);
		return new Result(gross, breakDeducted, work, split[0], split[1], split[2], lateNight);
	}

	/**
	 * 総労働時間を、所定内・法定内残業・時間外に分ける。合計は work に等しい。
	 *
	 * @return {所定内, 法定内残業, 時間外}
	 */
	public static int[] breakdown(int work, int scheduledNet) {
		int overtime = Math.max(0, work - LEGAL_DAILY_MINUTES);
		int withinLegal = work - overtime;
		int scheduled = Math.min(withinLegal, scheduledNet);
		return new int[] { scheduled, withinLegal - scheduled, overtime };
	}

	/** 深夜(22:00〜翌5:00)との重なり。前日・当日・翌日の深夜帯を見る。 */
	static int lateNightMinutes(LocalDate workDate, LocalDateTime from, LocalDateTime to) {
		int total = 0;
		for (int offset = -1; offset <= 1; offset++) {
			LocalDate d = workDate.plusDays(offset);
			LocalDateTime ns = d.atTime(LATE_NIGHT_START);
			LocalDateTime ne = d.plusDays(1).atTime(LATE_NIGHT_END);
			total += Math.max(0, minutes(max(from, ns), min(to, ne)));
		}
		return total;
	}

	/** 数えた時間(休憩を引く前)に対して、休憩が法定の下限に足りないか。 */
	public static boolean breakShort(int grossMinutes, int breakMinutes) {
		return (grossMinutes > 480 && breakMinutes < BREAK_OVER_8H)
				|| (grossMinutes > 360 && breakMinutes < BREAK_OVER_6H);
	}

	/** 出勤・退勤が予定の開始・終了と threshold 分以上ずれているか(予定がある日だけ)。 */
	public static boolean largeDifference(LocalDate workDate, LocalDateTime clockIn, LocalDateTime clockOut,
			Schedule schedule, int thresholdMinutes) {
		if (schedule == null) {
			return false;
		}
		LocalDateTime in = clockIn.truncatedTo(ChronoUnit.MINUTES);
		LocalDateTime out = clockOut.truncatedTo(ChronoUnit.MINUTES);
		return Math.abs(minutes(schedule.windowStart(workDate), in)) >= thresholdMinutes
				|| Math.abs(minutes(schedule.windowEnd(workDate), out)) >= thresholdMinutes;
	}

	private static int minutes(LocalDateTime a, LocalDateTime b) {
		return (int) Duration.between(a, b).toMinutes();
	}

	private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
		return a.isAfter(b) ? a : b;
	}

	private static LocalDateTime min(LocalDateTime a, LocalDateTime b) {
		return a.isBefore(b) ? a : b;
	}
}
