package shift.scheduling.shift_scheduling.employee;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * 開発用のダミー従業員を登録する(dev プロファイルのみ)。実在の人物ではない。
 */
@Component
@Profile("dev")
@RequiredArgsConstructor
public class DevDataInitializer implements ApplicationRunner {

	/** 開発用ダミー従業員の共通パスワード。 */
	public static final String DEV_PASSWORD = "password";

	private final EmployeeRepository employeeRepository;
	private final PasswordEncoder passwordEncoder;
	private final Clock clock;

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (employeeRepository.count() > 0) {
			return;
		}
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDate hireDate = LocalDate.of(2026, 4, 1);
		String hash = passwordEncoder.encode(DEV_PASSWORD);

		employeeRepository.save(new Employee("A001", "山田 太郎", hash, Role.ADMIN, hireDate, 1, now));
		employeeRepository.save(new Employee("S001", "佐藤 花子", hash, Role.STAFF, hireDate, 2, now));
		employeeRepository.save(new Employee("S002", "鈴木 一郎", hash, Role.STAFF, hireDate, 3, now));
		Employee disabled = new Employee("S099", "高橋 次郎(無効)", hash, Role.STAFF, hireDate, 99, now);
		disabled.disable(now);
		employeeRepository.save(disabled);
	}
}
