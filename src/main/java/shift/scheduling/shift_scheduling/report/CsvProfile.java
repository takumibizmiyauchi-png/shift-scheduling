package shift.scheduling.shift_scheduling.report;

import java.util.List;

/**
 * 給与連携CSVの項目名の対応表。設定 `csv.profile` で選ぶ。
 * 給与ソフトごとの形式(例: freee人事労務)は、公式ヘルプで取込仕様を確認してからここに追加する。
 */
public enum CsvProfile {
	STANDARD("standard", List.of("社員ID", "氏名", "集計開始日", "集計終了日", "出勤日数", "総労働時間(分)", "法定内残業(分)",
			"時間外労働(分)", "深夜労働(分)", "有給日数", "欠勤日数"));

	private final String key;
	private final List<String> headers;

	CsvProfile(String key, List<String> headers) {
		this.key = key;
		this.headers = headers;
	}

	public List<String> headers() {
		return headers;
	}

	/** 知らない名前のときは標準形式にする。 */
	public static CsvProfile of(String key) {
		for (CsvProfile p : values()) {
			if (p.key.equals(key)) {
				return p;
			}
		}
		return STANDARD;
	}
}
