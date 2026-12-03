package shift.scheduling.shift_scheduling.leave;

/** 有給申請の状態。 */
public enum LeaveStatus {
	PENDING("承認待ち"),
	APPROVED("承認済み"),
	REJECTED("却下");

	private final String label;

	LeaveStatus(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}
}
