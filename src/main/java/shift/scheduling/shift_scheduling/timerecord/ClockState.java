package shift.scheduling.shift_scheduling.timerecord;

/** 出勤登録画面の状態。 */
public enum ClockState {
	/** 未出勤: 出勤ボタンだけ表示する。 */
	NOT_CLOCKED_IN,
	/** 出勤済みで未退勤: 退勤ボタンだけ表示する。日付が変わっても続く(夜勤)。 */
	CLOCKED_IN,
	/** 退勤済み: 「本日の打刻は完了」を表示する。 */
	DONE
}
