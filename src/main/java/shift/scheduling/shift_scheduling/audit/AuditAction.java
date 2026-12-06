package shift.scheduling.shift_scheduling.audit;

/**
 * 監査ログの操作種別(要件定義書 2.12 の対象)。
 */
public enum AuditAction {
	LOGIN("ログイン"),
	LOCK("ロック"),
	UNLOCK("ロック解除"),
	CLOCK_IN("出勤打刻"),
	CLOCK_OUT("退勤打刻"),
	SHIFT_UPDATE("シフト変更"),
	SHIFT_CONFIRM("シフト確定"),
	APPROVE("承認"),
	REJECT("差戻し"),
	CANCEL_APPROVAL("承認取消"),
	TIME_RECORD_EDIT("打刻修正"),
	CSV_EXPORT("CSV出力"),
	LEAVE_APPROVE("有給の承認"),
	LEAVE_REJECT("有給の却下"),
	MONTHLY_CLOSE("月次の締め"),
	MONTHLY_REOPEN("締めの取消"),
	SETTING_UPDATE("設定変更");

	private final String label;

	AuditAction(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}
}
