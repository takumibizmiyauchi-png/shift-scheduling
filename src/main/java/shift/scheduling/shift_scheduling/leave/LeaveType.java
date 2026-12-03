package shift.scheduling.shift_scheduling.leave;

/** 有給の種類。午前・午後は1日だけ申請できる。 */
public enum LeaveType {
	FULL("全日"),
	AM("午前"),
	PM("午後");

	private final String label;

	LeaveType(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}
}
