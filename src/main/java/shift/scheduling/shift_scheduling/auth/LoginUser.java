package shift.scheduling.shift_scheduling.auth;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import shift.scheduling.shift_scheduling.employee.Role;

/**
 * ログイン中の従業員。username は社員ID。
 */
public class LoginUser implements UserDetails {

	private static final long serialVersionUID = 1L;

	private final Long employeeId;
	private final String employeeCode;
	private final String name;
	private final String passwordHash;
	private final Role role;
	private final boolean enabled;
	private final boolean locked;

	public LoginUser(Long employeeId, String employeeCode, String name, String passwordHash, Role role,
			boolean enabled, boolean locked) {
		this.employeeId = employeeId;
		this.employeeCode = employeeCode;
		this.name = name;
		this.passwordHash = passwordHash;
		this.role = role;
		this.enabled = enabled;
		this.locked = locked;
	}

	public Long getEmployeeId() {
		return employeeId;
	}

	public String getName() {
		return name;
	}

	public Role getRole() {
		return role;
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return List.of(new SimpleGrantedAuthority(role.authority()));
	}

	@Override
	public String getPassword() {
		return passwordHash;
	}

	@Override
	public String getUsername() {
		return employeeCode;
	}

	@Override
	public boolean isAccountNonLocked() {
		return !locked;
	}

	@Override
	public boolean isEnabled() {
		return enabled;
	}
}
