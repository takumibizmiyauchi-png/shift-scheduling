package shift.scheduling.shift_scheduling.employee;

/**
 * 権限。Spring Security では "ROLE_" を付けた名前で扱う。
 */
public enum Role {
	ADMIN("管理者"),
	STAFF("一般従業員");

	private final String label;

	Role(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}

	public String authority() {
		return "ROLE_" + name();
	}
}
