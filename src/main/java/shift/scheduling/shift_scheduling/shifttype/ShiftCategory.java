package shift.scheduling.shift_scheduling.shifttype;

/**
 * 勤務形態の種類。休日・有給は時刻を持たない。
 */
public enum ShiftCategory {
	WORK("勤務"),
	DAY_OFF("休日"),
	PAID_LEAVE("有給");

	private final String label;

	ShiftCategory(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}

	public boolean hasTime() {
		return this == WORK;
	}
}
