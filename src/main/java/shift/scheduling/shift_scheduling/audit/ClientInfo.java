package shift.scheduling.shift_scheduling.audit;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 監査ログに残す接続元の情報。
 */
public record ClientInfo(String ipAddress, String userAgent) {

	public static ClientInfo from(HttpServletRequest request) {
		return new ClientInfo(request.getRemoteAddr(), request.getHeader("User-Agent"));
	}
}
