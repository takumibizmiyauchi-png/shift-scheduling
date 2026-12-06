package shift.scheduling.shift_scheduling.setting;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.audit.AuditAction;
import shift.scheduling.shift_scheduling.audit.AuditLogService;
import shift.scheduling.shift_scheduling.audit.AuditResult;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.employee.Employee;

/**
 * 設定値の読み出し。DB に無い項目は初期値を返す。
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SettingService {

	private final SettingRepository settingRepository;
	private final AuditLogService auditLogService;
	private final Clock clock;

	/** 設定画面の1行分。 */
	public record Row(SettingKey key, String value) {
	}

	/** 設定画面の一覧(定義順)。 */
	public List<Row> rows() {
		List<Row> rows = new ArrayList<>();
		for (SettingKey k : SettingKey.values()) {
			rows.add(new Row(k, getString(k)));
		}
		return rows;
	}

	/**
	 * 設定をまとめて更新する。1つでも不正なら何も保存せず、項目ごとの理由を返す。
	 * 変更があった項目だけ保存し、監査ログに「項目: 旧 → 新」を残す。
	 *
	 * @param input 設定キー → 入力値(送られてこない項目は変更しない)
	 * @return 不正な項目(設定キー → 理由)。空なら保存済み
	 */
	@Transactional
	public Map<String, String> update(Map<String, String> input, Employee actor, ClientInfo client) {
		Map<String, String> errors = new LinkedHashMap<>();
		Map<SettingKey, String> next = new LinkedHashMap<>();
		for (SettingKey k : SettingKey.values()) {
			if (!input.containsKey(k.key())) {
				continue;
			}
			String normalized = k.normalize(input.get(k.key()));
			if (normalized == null) {
				errors.put(k.key(), k.error(input.get(k.key())));
			} else {
				next.put(k, normalized);
			}
		}
		if (!errors.isEmpty()) {
			return errors;
		}
		LocalDateTime now = LocalDateTime.now(clock);
		List<String> changes = new ArrayList<>();
		for (Map.Entry<SettingKey, String> e : next.entrySet()) {
			SettingKey k = e.getKey();
			String before = getString(k);
			if (before.equals(e.getValue())) {
				continue;
			}
			Setting row = settingRepository.findById(k.key()).orElseGet(() -> settingRepository.save(new Setting(k, now)));
			row.update(e.getValue(), now);
			changes.add("%s: %s → %s".formatted(k.key(), before, e.getValue()));
		}
		if (!changes.isEmpty()) {
			auditLogService.record(AuditAction.SETTING_UPDATE, AuditResult.SUCCESS, actor.getEmployeeCode(), client,
					String.join(" / ", changes));
		}
		return errors;
	}

	public String getString(SettingKey key) {
		return settingRepository.findById(key.key())
				.map(Setting::getSettingValue)
				.orElse(key.defaultValue());
	}

	public int getInt(SettingKey key) {
		return Integer.parseInt(getString(key));
	}

	public int lockoutMaxAttempts() {
		return getInt(SettingKey.LOCKOUT_MAX_ATTEMPTS);
	}

	public Duration lockoutDuration() {
		return Duration.ofHours(getInt(SettingKey.LOCKOUT_DURATION_HOURS));
	}

	/** 予定との差を警告する分数。 */
	public int scheduleDiffMinutes() {
		return getInt(SettingKey.WARNING_SCHEDULE_DIFF_MINUTES);
	}
}
