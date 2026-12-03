package shift.scheduling.shift_scheduling.common;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.attendance.AttendanceService;
import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.employee.Role;

/**
 * ログイン後の入口(ホーム)。承認待ち(管理者)と差戻し(本人)の件数をバッジで知らせる。
 */
@Controller
@RequiredArgsConstructor
public class HomeController {

	private final AttendanceService attendanceService;
	private final shift.scheduling.shift_scheduling.leave.LeaveService leaveService;

	@GetMapping("/")
	public String root() {
		return "redirect:/home";
	}

	@GetMapping("/home")
	public String home(@AuthenticationPrincipal LoginUser login, Model model) {
		model.addAttribute("rejectedCount", attendanceService.rejectedCount(login.getEmployeeId()));
		boolean admin = login.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(Role.ADMIN.authority()));
		model.addAttribute("pendingCount", admin ? attendanceService.pendingCount() : 0L);
		model.addAttribute("pendingLeaveCount", admin ? leaveService.pendingCount() : 0L);
		return "home";
	}
}
