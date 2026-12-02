package shift.scheduling.shift_scheduling.audit;

public enum AuditResult {
	SUCCESS("成功"),
	FAILURE("失敗");

	private final String label;

	AuditResult(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}
}
