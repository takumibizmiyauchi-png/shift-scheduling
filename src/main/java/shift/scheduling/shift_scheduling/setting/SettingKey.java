package shift.scheduling.shift_scheduling.setting;

/**
 * 設定項目と初期値(docs/er-diagram.md の「settings の初期値」と対応)。
 */
public enum SettingKey {
	LOCKOUT_MAX_ATTEMPTS("lockout.max_attempts", "5", "ロックまでの失敗回数"),
	LOCKOUT_DURATION_HOURS("lockout.duration_hours", "12", "ロック時間(時間)"),
	PREMIUM_OVERTIME_RATE("premium.overtime_rate", "1.25", "時間外の割増率"),
	PREMIUM_LATE_NIGHT_RATE("premium.late_night_rate", "1.25", "深夜の割増率"),
	WARNING_SCHEDULE_DIFF_MINUTES("warning.schedule_diff_minutes", "30", "予定との差の警告(分)"),
	SHIFT_WEEK_START_DAY("shift.week_start_day", "MONDAY", "休日チェックの週の始まり"),
	SHIFT_MIN_DAYS_OFF_PER_WEEK("shift.min_days_off_per_week", "1", "1週間に必要な休日の日数"),
	CSV_ALLOW_WITH_PENDING("csv.allow_with_pending", "false", "承認待ちが残る月のCSV出力"),
	CSV_PROFILE("csv.profile", "standard", "使うCSV形式");

	private final String key;
	private final String defaultValue;
	private final String description;

	SettingKey(String key, String defaultValue, String description) {
		this.key = key;
		this.defaultValue = defaultValue;
		this.description = description;
	}

	public String key() {
		return key;
	}

	public String defaultValue() {
		return defaultValue;
	}

	public String description() {
		return description;
	}
}
