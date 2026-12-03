package shift.scheduling.shift_scheduling.attendance;

/** 勤務日報の状態。 */
public enum AttendanceStatus {
	DRAFT("未確定"),
	PENDING("承認待ち"),
	APPROVED("承認済み"),
	REJECTED("差戻し");

	private final String label;

	AttendanceStatus(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}
}
