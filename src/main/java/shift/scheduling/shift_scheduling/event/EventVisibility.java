package shift.scheduling.shift_scheduling.event;

/** スケジュールの公開範囲。 */
public enum EventVisibility {
	PRIVATE("本人のみ"),
	PUBLIC("全員");

	private final String label;

	EventVisibility(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}
}
