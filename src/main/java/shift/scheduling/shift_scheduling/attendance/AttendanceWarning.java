package shift.scheduling.shift_scheduling.attendance;

/** 日報の警告。警告のある日報は一括承認の対象外で、1件ずつ確認する。 */
public enum AttendanceWarning {
	MISSING_CLOCK_OUT("退勤の打刻漏れ"),
	UNSCHEDULED("予定外出勤"),
	SCHEDULE_DIFF("予定との大きな差"),
	BREAK_SHORT("休憩の不足"),
	DOUBLE_ATTENDANCE("同日の二重出勤");

	private final String label;

	AttendanceWarning(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}
}
