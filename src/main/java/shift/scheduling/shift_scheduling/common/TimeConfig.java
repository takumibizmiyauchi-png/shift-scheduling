package shift.scheduling.shift_scheduling.common;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 時刻の設定。アプリ内の「現在時刻」はすべてこの Clock から取得する(テストで時刻を差し替えるため)。
 */
@Configuration
public class TimeConfig {

	/** アプリで使うタイムゾーン(日本時間)。 */
	public static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");

	@Bean
	public Clock clock() {
		return Clock.system(ZONE);
	}
}
