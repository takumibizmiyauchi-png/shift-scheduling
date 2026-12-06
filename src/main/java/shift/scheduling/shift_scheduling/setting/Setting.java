package shift.scheduling.shift_scheduling.setting;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 設定値(settings)。キーと値の組で持つ。
 */
@Entity
@Table(name = "settings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Setting {

	@Id
	@Column(length = 100)
	private String settingKey;

	@Column(nullable = false, length = 200)
	private String settingValue;

	@Column(length = 200)
	private String description;

	@Column(nullable = false)
	private LocalDateTime updatedAt;

	public Setting(SettingKey key, LocalDateTime now) {
		this.settingKey = key.key();
		this.settingValue = key.defaultValue();
		this.description = key.description();
		this.updatedAt = now;
	}

	public void update(String value, LocalDateTime now) {
		this.settingValue = value;
		this.updatedAt = now;
	}
}
