package shift.scheduling.shift_scheduling.timerecord;

public enum RecordType {
	CLOCK_IN("出勤"),
	CLOCK_OUT("退勤");

	private final String label;

	RecordType(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}
}
