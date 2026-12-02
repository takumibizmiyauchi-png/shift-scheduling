package shift.scheduling.shift_scheduling.auth;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;

/**
 * 社員IDから従業員を読み込む。ロック中・無効の判定もここで渡し、
 * Spring Security がパスワード確認の前にチェックする。
 */
@Service
@RequiredArgsConstructor
public class LoginUserDetailsService implements UserDetailsService {

	private final EmployeeRepository employeeRepository;
	private final Clock clock;

	@Override
	@Transactional(readOnly = true)
	public UserDetails loadUserByUsername(String employeeCode) {
		Employee e = employeeRepository.findByEmployeeCode(employeeCode)
				.orElseThrow(() -> new UsernameNotFoundException("not found"));
		return new LoginUser(e.getId(), e.getEmployeeCode(), e.getName(), e.getPasswordHash(), e.getRole(),
				e.isEnabled(), e.isLockedAt(LocalDateTime.now(clock)));
	}
}
