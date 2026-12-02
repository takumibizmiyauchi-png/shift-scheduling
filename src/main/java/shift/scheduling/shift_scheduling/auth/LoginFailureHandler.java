package shift.scheduling.shift_scheduling.auth;

import java.io.IOException;

import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.audit.ClientInfo;

/**
 * ログイン失敗時の処理。
 * ロック中は「管理者に解除を依頼」の案内、それ以外は共通の文言を表示する。
 */
@Component
@RequiredArgsConstructor
public class LoginFailureHandler implements AuthenticationFailureHandler {

	private final AccountLockService accountLockService;
	private final RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();

	@Override
	public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException exception) throws IOException {
		String code = employeeCode(request);
		ClientInfo client = ClientInfo.from(request);

		if (exception instanceof LockedException) {
			accountLockService.recordRejected(code, client, "ロック中");
			redirectStrategy.sendRedirect(request, response, "/login?locked");
			return;
		}
		if (exception instanceof DisabledException) {
			accountLockService.recordRejected(code, client, "無効な従業員");
			redirectStrategy.sendRedirect(request, response, "/login?error");
			return;
		}
		boolean lockedNow = accountLockService.recordFailure(code, client);
		redirectStrategy.sendRedirect(request, response, lockedNow ? "/login?locked" : "/login?error");
	}

	private static String employeeCode(HttpServletRequest request) {
		String code = request.getParameter(SecurityConfig.USERNAME_PARAMETER);
		return code == null ? "" : code.trim();
	}
}
