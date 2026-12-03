package shift.scheduling.shift_scheduling.employee;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** 従業員の登録・編集フォーム。 */
@Getter
@Setter
public class EmployeeForm {

	@NotBlank(message = "社員IDを入力してください")
	@Pattern(regexp = "[A-Za-z0-9_-]{1,20}", message = "社員IDは半角英数字・ハイフン・アンダースコアで20文字以内にしてください")
	private String employeeCode;

	@NotBlank(message = "氏名を入力してください")
	@Size(max = 50, message = "氏名は50文字以内で入力してください")
	private String name;

	@NotNull(message = "権限を選んでください")
	private Role role = Role.STAFF;

	@NotNull(message = "入社日を入力してください")
	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate hireDate;

	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate retireDate;

	@Min(value = 0, message = "表示順は0以上にしてください")
	private int displayOrder;

	/** 登録時は必須、編集時は空なら変更しない。 */
	private String password;

	static EmployeeForm of(Employee e) {
		EmployeeForm f = new EmployeeForm();
		f.employeeCode = e.getEmployeeCode();
		f.name = e.getName();
		f.role = e.getRole();
		f.hireDate = e.getHireDate();
		f.retireDate = e.getRetireDate();
		f.displayOrder = e.getDisplayOrder();
		return f;
	}
}
