package shift.scheduling.shift_scheduling.support;

import java.time.Instant;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import shift.scheduling.shift_scheduling.common.TimeConfig;

@TestConfiguration
public class TestClockConfig {

	public static final Instant BASE_TIME = Instant.parse("2026-12-01T00:00:00Z"); // 日本時間 9:00

	@Bean
	@Primary
	public MutableClock testClock() {
		return new MutableClock(BASE_TIME, TimeConfig.ZONE);
	}
}
