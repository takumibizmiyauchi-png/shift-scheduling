package shift.scheduling.shift_scheduling.attendance;

import org.springframework.stereotype.Component;

/** 画面用の表示整形。テンプレートから `@fmt` で呼ぶ。 */
@Component("fmt")
public class AttendanceFormat {

	/** 分を「H:MM」にする。null は「-」。 */
	public String hm(Integer minutes) {
		if (minutes == null) {
			return "-";
		}
		return "%d:%02d".formatted(minutes / 60, minutes % 60);
	}
}
