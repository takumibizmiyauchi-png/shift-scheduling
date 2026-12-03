package shift.scheduling.shift_scheduling.attendance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import shift.scheduling.shift_scheduling.attendance.WorkTimeCalculator.Result;
import shift.scheduling.shift_scheduling.attendance.WorkTimeCalculator.Schedule;

/** 勤務時間の計算テスト(休憩の控除、夜勤の日またぎ、深夜、月またぎ、時間外)。 */
class WorkTimeCalculatorTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 1);
	private static final Schedule NORMAL = new Schedule(LocalTime.of(8, 0), LocalTime.of(17, 0), 60);
	private static final Schedule EARLY = new Schedule(LocalTime.of(5, 0), LocalTime.of(12, 0), 45);
	private static final Schedule NIGHT = new Schedule(LocalTime.of(20, 0), LocalTime.of(5, 0), 60);

	private static LocalDateTime t(LocalDate d, int h, int m) {
		return d.atTime(h, m);
	}

	private static Result calc(Schedule s, LocalDateTime in, LocalDateTime out) {
		return WorkTimeCalculator.calculate(DAY, in, out, s);
	}

	@Test
	@DisplayName("通常勤務 8:00〜17:00 は、休憩60分を引いて8時間")
	void normalDay() {
		Result r = calc(NORMAL, t(DAY, 8, 0), t(DAY, 17, 0));
		assertThat(r.grossMinutes()).isEqualTo(540);
		assertThat(r.breakMinutes()).isEqualTo(60);
		assertThat(r.workMinutes()).isEqualTo(480);
		assertThat(r.scheduledMinutes()).isEqualTo(480);
		assertThat(r.legalOvertimeMinutes()).isZero();
		assertThat(r.overtimeMinutes()).isZero();
		assertThat(r.lateNightMinutes()).isZero();
	}

	@Test
	@DisplayName("予定の時間帯の外(早出・残業)は数えない")
	void outsideWindowNotCounted() {
		Result r = calc(NORMAL, t(DAY, 7, 30), t(DAY, 18, 30));
		assertThat(r.workMinutes()).isEqualTo(480);
	}

	@Test
	@DisplayName("遅刻・早退は、その分だけ減る")
	void lateAndEarlyLeave() {
		assertThat(calc(NORMAL, t(DAY, 8, 30), t(DAY, 17, 0)).workMinutes()).isEqualTo(450);
		assertThat(calc(NORMAL, t(DAY, 8, 0), t(DAY, 16, 0)).workMinutes()).isEqualTo(420);
	}

	@Test
	@DisplayName("分未満は切り捨てる")
	void truncatesSeconds() {
		Result r = calc(NORMAL, LocalDateTime.of(2026, 12, 1, 8, 0, 59), LocalDateTime.of(2026, 12, 1, 12, 0, 59));
		assertThat(r.grossMinutes()).isEqualTo(240);
	}

	@Test
	@DisplayName("休憩は、数えた時間を上限に引く")
	void breakCappedByGross() {
		Result r = calc(NORMAL, t(DAY, 8, 0), t(DAY, 8, 30));
		assertThat(r.breakMinutes()).isEqualTo(30);
		assertThat(r.workMinutes()).isZero();
	}

	@Test
	@DisplayName("打刻が予定と重ならなければ0")
	void noOverlap() {
		Result r = calc(NORMAL, t(DAY, 18, 0), t(DAY, 19, 0));
		assertThat(r.workMinutes()).isZero();
		assertThat(r.lateNightMinutes()).isZero();
	}

	@Test
	@DisplayName("早番 5:00〜12:00(休憩45分)は6時間15分。5時ちょうどは深夜に入らない")
	void earlyShift() {
		Result r = calc(EARLY, t(DAY, 4, 0), t(DAY, 12, 0));
		assertThat(r.grossMinutes()).isEqualTo(420);
		assertThat(r.workMinutes()).isEqualTo(375);
		assertThat(r.lateNightMinutes()).isZero();
	}

	@Test
	@DisplayName("夜勤 20:00〜翌5:00 は、日をまたいで勤務8時間・深夜7時間")
	void nightShift() {
		Result r = calc(NIGHT, t(DAY, 20, 0), t(DAY.plusDays(1), 5, 0));
		assertThat(r.grossMinutes()).isEqualTo(540);
		assertThat(r.workMinutes()).isEqualTo(480);
		assertThat(r.lateNightMinutes()).isEqualTo(420);
		assertThat(r.overtimeMinutes()).isZero();
	}

	@Test
	@DisplayName("夜勤の遅刻(21:00出勤)は、深夜の分は変わらず勤務が1時間減る")
	void nightShiftLate() {
		Result r = calc(NIGHT, t(DAY, 21, 0), t(DAY.plusDays(1), 5, 0));
		assertThat(r.workMinutes()).isEqualTo(420);
		assertThat(r.lateNightMinutes()).isEqualTo(420);
	}

	@Test
	@DisplayName("月またぎの夜勤(12/31 → 1/1)も勤務開始日で計算でき、深夜は7時間")
	void nightShiftAcrossMonth() {
		LocalDate dec31 = LocalDate.of(2026, 12, 31);
		Result r = WorkTimeCalculator.calculate(dec31, t(dec31, 20, 0), t(dec31.plusDays(1), 5, 0), NIGHT);
		assertThat(r.workMinutes()).isEqualTo(480);
		assertThat(r.lateNightMinutes()).isEqualTo(420);
	}

	@Test
	@DisplayName("勤務の途中で深夜に入る場合(遅番 12:00〜20:00 を延長した 14:00〜23:00 の予定)")
	void lateNightPartial() {
		Schedule s = new Schedule(LocalTime.of(14, 0), LocalTime.of(23, 0), 60);
		Result r = calc(s, t(DAY, 14, 0), t(DAY, 23, 0));
		assertThat(r.lateNightMinutes()).isEqualTo(60);
		assertThat(r.workMinutes()).isEqualTo(480);
	}

	@Test
	@DisplayName("予定が8時間超(9:00〜19:30、休憩60分)なら、8時間を超えた90分が時間外")
	void overtimeFromLongSchedule() {
		Schedule s = new Schedule(LocalTime.of(9, 0), LocalTime.of(19, 30), 60);
		Result r = calc(s, t(DAY, 9, 0), t(DAY, 19, 30));
		assertThat(r.workMinutes()).isEqualTo(570);
		assertThat(r.scheduledMinutes()).isEqualTo(480);
		assertThat(r.overtimeMinutes()).isEqualTo(90);
		assertThat(r.legalOvertimeMinutes()).isZero();
	}

	@Test
	@DisplayName("予定外出勤は、出勤〜退勤をそのまま数える(休憩は引かない)。8時間超は時間外")
	void unscheduled() {
		Result r = calc(null, t(DAY, 9, 0), t(DAY, 18, 30));
		assertThat(r.workMinutes()).isEqualTo(570);
		assertThat(r.scheduledMinutes()).isEqualTo(480);
		assertThat(r.overtimeMinutes()).isEqualTo(90);
		assertThat(r.breakMinutes()).isZero();
	}

	@Test
	@DisplayName("所定内・法定内残業・時間外の分け方(合計は総労働時間と一致)")
	void breakdownPartition() {
		assertThat(WorkTimeCalculator.breakdown(450, 400)).containsExactly(400, 50, 0);
		assertThat(WorkTimeCalculator.breakdown(540, 400)).containsExactly(400, 80, 60);
		assertThat(WorkTimeCalculator.breakdown(300, 400)).containsExactly(300, 0, 0);
		assertThat(WorkTimeCalculator.breakdown(480, 480)).containsExactly(480, 0, 0);
		assertThat(WorkTimeCalculator.breakdown(481, 480)).containsExactly(480, 0, 1);
	}

	@Test
	@DisplayName("休憩の不足: 6時間超で45分、8時間超で60分が下限")
	void breakShortage() {
		assertThat(WorkTimeCalculator.breakShort(360, 0)).isFalse();
		assertThat(WorkTimeCalculator.breakShort(361, 44)).isTrue();
		assertThat(WorkTimeCalculator.breakShort(361, 45)).isFalse();
		assertThat(WorkTimeCalculator.breakShort(480, 45)).isFalse();
		assertThat(WorkTimeCalculator.breakShort(481, 45)).isTrue();
		assertThat(WorkTimeCalculator.breakShort(481, 60)).isFalse();
	}

	@Test
	@DisplayName("予定との差: 閾値ちょうどから警告、予定外出勤は対象外")
	void largeDifference() {
		assertThat(WorkTimeCalculator.largeDifference(DAY, t(DAY, 8, 29), t(DAY, 17, 0), NORMAL, 30)).isFalse();
		assertThat(WorkTimeCalculator.largeDifference(DAY, t(DAY, 8, 30), t(DAY, 17, 0), NORMAL, 30)).isTrue();
		assertThat(WorkTimeCalculator.largeDifference(DAY, t(DAY, 8, 0), t(DAY, 16, 30), NORMAL, 30)).isTrue();
		assertThat(WorkTimeCalculator.largeDifference(DAY, t(DAY, 7, 30), t(DAY, 17, 0), NORMAL, 30)).isTrue();
		assertThat(WorkTimeCalculator.largeDifference(DAY, t(DAY, 0, 0), t(DAY, 23, 0), null, 30)).isFalse();
		// 夜勤の退勤は翌日の予定終了と比べる
		assertThat(WorkTimeCalculator.largeDifference(DAY, t(DAY, 20, 0), t(DAY.plusDays(1), 5, 10), NIGHT, 30)).isFalse();
	}
}
