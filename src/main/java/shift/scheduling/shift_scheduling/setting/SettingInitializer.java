package shift.scheduling.shift_scheduling.setting;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * 起動時に、DB に無い設定項目を初期値で登録する(既存の値は変更しない)。
 */
@Component
@RequiredArgsConstructor
public class SettingInitializer implements ApplicationRunner {

	private final SettingRepository settingRepository;
	private final Clock clock;

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		LocalDateTime now = LocalDateTime.now(clock);
		for (SettingKey key : SettingKey.values()) {
			if (!settingRepository.existsById(key.key())) {
				settingRepository.save(new Setting(key, now));
			}
		}
	}
}
