package shift.scheduling.shift_scheduling.employee;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/** 従業員の登録・編集・無効化(F02)。物理削除はしない。 */
@Service
@RequiredArgsConstructor
public class EmployeeService {

	public static final int MIN_PASSWORD_LENGTH = 8;

	private final EmployeeRepository repository;
	private final PasswordEncoder passwordEncoder;
	private final Clock clock;

	@Transactional(readOnly = true)
	public Employee get(Long id) {
		return repository.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("従業員が見つかりません: " + id));
	}

	/** 入力の組み合わせの誤りを返す(フィールド名→メッセージ)。editId が null なら登録。 */
	@Transactional(readOnly = true)
	public java.util.Map<String, String> validate(EmployeeForm form, Long editId) {
		java.util.Map<String, String> errors = new java.util.LinkedHashMap<>();
		String code = form.getEmployeeCode() == null ? "" : form.getEmployeeCode().trim();
		if (editId == null && !code.isEmpty() && repository.existsByEmployeeCode(code)) {
			errors.put("employeeCode", "この社員IDは既に使われています");
		}
		if (form.getHireDate() != null && form.getRetireDate() != null
				&& form.getRetireDate().isBefore(form.getHireDate())) {
			errors.put("retireDate", "退職日は入社日以降にしてください");
		}
		String pw = form.getPassword();
		boolean empty = pw == null || pw.isEmpty();
		if (editId == null && empty) {
			errors.put("password", "初期パスワードを入力してください");
		} else if (!empty && pw.length() < MIN_PASSWORD_LENGTH) {
			errors.put("password", "パスワードは" + MIN_PASSWORD_LENGTH + "文字以上にしてください");
		}
		return errors;
	}

	@Transactional
	public Employee create(EmployeeForm form) {
		LocalDateTime now = LocalDateTime.now(clock);
		Employee e = new Employee(form.getEmployeeCode().trim(), form.getName().trim(),
				passwordEncoder.encode(form.getPassword()), form.getRole(), form.getHireDate(),
				form.getDisplayOrder(), now);
		e.updateProfile(e.getName(), e.getRole(), form.getHireDate(), form.getRetireDate(),
				form.getDisplayOrder(), now);
		return repository.save(e);
	}

	/** 自分自身の権限を管理者以外に変えることはできない。 */
	@Transactional
	public void update(Long id, EmployeeForm form, String actorCode) {
		LocalDateTime now = LocalDateTime.now(clock);
		Employee e = get(id);
		Role role = e.getEmployeeCode().equals(actorCode) ? e.getRole() : form.getRole();
		e.updateProfile(form.getName().trim(), role, form.getHireDate(), form.getRetireDate(),
				form.getDisplayOrder(), now);
		if (form.getPassword() != null && !form.getPassword().isEmpty()) {
			e.changePasswordHash(passwordEncoder.encode(form.getPassword()), now);
		}
	}

	/** 有効・無効を切り替える。自分自身は無効にできない。 @return 切替後に有効か */
	@Transactional
	public boolean toggleEnabled(Long id, String actorCode) {
		LocalDateTime now = LocalDateTime.now(clock);
		Employee e = get(id);
		if (e.isEnabled()) {
			if (e.getEmployeeCode().equals(actorCode)) {
				throw new IllegalStateException("自分自身は無効にできません");
			}
			e.disable(now);
		} else {
			e.enable(now);
		}
		return e.isEnabled();
	}
}
