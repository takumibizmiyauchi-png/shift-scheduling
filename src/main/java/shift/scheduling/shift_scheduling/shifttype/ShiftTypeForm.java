package shift.scheduling.shift_scheduling.shifttype;

import java.time.LocalTime;

import org.springframework.format.annotation.DateTimeFormat;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 勤務形態の登録・編集フォーム。 */
@Getter
@Setter
public class ShiftTypeForm {

	@NotBlank(message = "名称を入力してください")
	@Size(max = 30, message = "名称は30文字以内で入力してください")
	private String name;

	@NotNull(message = "種類を選んでください")
	private ShiftCategory category = ShiftCategory.WORK;

	@DateTimeFormat(pattern = "HH:mm")
	private LocalTime startTime;

	@DateTimeFormat(pattern = "HH:mm")
	private LocalTime endTime;

	@Min(value = 0, message = "休憩は0分以上で入力してください")
	@Max(value = 480, message = "休憩は480分以内で入力してください")
	private int breakMinutes;

	@Pattern(regexp = "#[0-9a-fA-F]{6}", message = "色は #rrggbb の形式で入力してください")
	private String color = "#4f86c6";

	static ShiftTypeForm of(ShiftType t) {
		ShiftTypeForm f = new ShiftTypeForm();
		f.name = t.getName();
		f.category = t.getCategory();
		f.startTime = t.getStartTime();
		f.endTime = t.getEndTime();
		f.breakMinutes = t.getBreakMinutes();
		f.color = t.getColor();
		return f;
	}
}
