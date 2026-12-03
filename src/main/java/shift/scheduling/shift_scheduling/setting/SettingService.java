package shift.scheduling.shift_scheduling.setting;

import java.time.Duration;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * 設定値の読み出し。DB に無い項目は初期値を返す。
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SettingService {

	private final SettingRepository settingRepository;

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
