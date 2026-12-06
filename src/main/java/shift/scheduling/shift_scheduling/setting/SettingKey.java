package shift.scheduling.shift_scheduling.setting;

import java.math.BigDecimal;
import java.util.List;

/**
 * 設定項目と初期値(docs/er-diagram.md の「settings の初期値」と対応)。
 * 入力の種類と範囲もここで持ち、設定画面の検証に使う。
 * {@code inUse} が false の項目は、値は保存できるが、まだ画面や計算には使われていない。
 */
public enum SettingKey {
	LOCKOUT_MAX_ATTEMPTS("lockout.max_attempts", "5", "ロックまでの失敗回数", "回", Kind.INTEGER, 1, 20, List.of(), true),
	LOCKOUT_DURATION_HOURS("lockout.duration_hours", "12", "ロック時間", "時間", Kind.INTEGER, 1, 168, List.of(), true),
	PREMIUM_OVERTIME_RATE("premium.overtime_rate", "1.25", "時間外の割増率", "倍", Kind.DECIMAL, 1, 3, List.of(), false),
	PREMIUM_LATE_NIGHT_RATE("premium.late_night_rate", "1.25", "深夜の割増率", "倍", Kind.DECIMAL, 1, 3, List.of(), false),
	WARNING_SCHEDULE_DIFF_MINUTES("warning.schedule_diff_minutes", "30", "予定との差の警告", "分", Kind.INTEGER, 1, 240,
			List.of(), true),
	SHIFT_WEEK_START_DAY("shift.week_start_day", "MONDAY", "休日チェックの週の始まり", "", Kind.CHOICE, 0, 0,
			List.of("MONDAY"), false),
	SHIFT_MIN_DAYS_OFF_PER_WEEK("shift.min_days_off_per_week", "1", "1週間に必要な休日の日数", "日", Kind.INTEGER, 1, 7,
			List.of(), false),
	LABOR_OVERTIME_LIMIT_HOURS("labor.overtime_limit_hours", "45", "月の時間外労働の上限(超えると要注意)", "時間", Kind.INTEGER, 1, 200,
			List.of(), true),
	CSV_ALLOW_WITH_PENDING("csv.allow_with_pending", "false", "承認待ちが残る月のCSV出力", "", Kind.BOOLEAN, 0, 0,
			List.of(), true),
	CSV_PROFILE("csv.profile", "standard", "使うCSV形式", "", Kind.CHOICE, 0, 0, List.of("standard"), true);

	/** 値の種類。 */
	public enum Kind {
		INTEGER, DECIMAL, BOOLEAN, CHOICE
	}

	private final String key;
	private final String defaultValue;
	private final String description;
	private final String unit;
	private final Kind kind;
	private final int min;
	private final int max;
	private final List<String> choices;
	private final boolean inUse;

	SettingKey(String key, String defaultValue, String description, String unit, Kind kind, int min, int max,
			List<String> choices, boolean inUse) {
		this.key = key;
		this.defaultValue = defaultValue;
		this.description = description;
		this.unit = unit;
		this.kind = kind;
		this.min = min;
		this.max = max;
		this.choices = choices;
		this.inUse = inUse;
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

	public String unit() {
		return unit;
	}

	public Kind kind() {
		return kind;
	}

	public List<String> choices() {
		return choices;
	}

	public boolean inUse() {
		return inUse;
	}

	/** 範囲の説明(画面表示用)。範囲が無い種類は空。 */
	public String rangeText() {
		return switch (kind) {
		case INTEGER, DECIMAL -> "%d〜%d".formatted(min, max);
		default -> "";
		};
	}

	/**
	 * 入力値を検証し、保存する形に整える。
	 * @return 整えた値。不正なら {@code null}(理由は {@link #error(String)})
	 */
	public String normalize(String raw) {
		String v = raw == null ? "" : raw.trim();
		try {
			switch (kind) {
			case INTEGER: {
				int n = Integer.parseInt(v);
				return n >= min && n <= max ? Integer.toString(n) : null;
			}
			case DECIMAL: {
				BigDecimal d = new BigDecimal(v);
				if (d.compareTo(BigDecimal.valueOf(min)) < 0 || d.compareTo(BigDecimal.valueOf(max)) > 0) {
					return null;
				}
				return d.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
			}
			case BOOLEAN:
				return v.equals("true") || v.equals("false") ? v : null;
			case CHOICE:
				return choices.contains(v) ? v : null;
			default:
				return null;
			}
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** {@link #normalize(String)} が null を返したときの画面表示用の理由。 */
	public String error(String raw) {
		return switch (kind) {
		case INTEGER -> "%d〜%dの整数で入力してください。".formatted(min, max);
		case DECIMAL -> "%d〜%dの数(小数可)で入力してください。".formatted(min, max);
		case BOOLEAN -> "「する」か「しない」を選んでください。";
		case CHOICE -> "選択肢の中から選んでください。";
		};
	}

	/** 画面の保存済みキー(例: lockout.max_attempts)から探す。無ければ null。 */
	public static SettingKey ofKey(String key) {
		for (SettingKey k : values()) {
			if (k.key.equals(key)) {
				return k;
			}
		}
		return null;
	}
}
