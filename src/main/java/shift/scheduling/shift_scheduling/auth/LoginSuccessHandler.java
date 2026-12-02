package shift.scheduling.shift_scheduling.auth;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import shift.scheduling.shift_scheduling.audit.ClientInfo;

/**
 * ログイン成功時の処理。失敗回数を戻し、監査ログを残してからホームへ移動する。
 */
@Component
public class LoginSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

	private final AccountLockService accountLockService;

	public LoginSuccessHandler(AccountLockService accountLockService) {
		this.accountLockService = accountLockService;
		setDefaultTargetUrl("/home");
	}

	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
			Authentication authentication) throws ServletException, IOException {
		accountLockService.recordSuccess(authentication.getName(), ClientInfo.from(request));
		super.onAuthenticationSuccess(request, response, authentication);
	}
}
