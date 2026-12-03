package shift.scheduling.shift_scheduling.leave;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;

/** 有給の承認(管理者用、F11)。 */
@Controller
@RequestMapping("/admin/leaves")
@RequiredArgsConstructor
public class AdminLeaveController {

	private final LeaveService leaveService;
	private final EmployeeRepository employeeRepository;

	@GetMapping
	public String list(Model model) {
		model.addAttribute("rows", leaveService.all());
		return "admin/leaves";
	}

	@PostMapping("/{id}/approve")
	public String approve(@PathVariable Long id, @AuthenticationPrincipal LoginUser login, HttpServletRequest request,
			RedirectAttributes redirect) {
		return run(redirect, "承認しました。シフトを有給にし、日報を作成しました。",
				() -> leaveService.approve(id, actor(login), ClientInfo.from(request)));
	}

	@PostMapping("/{id}/reject")
	public String reject(@PathVariable Long id, @RequestParam(required = false) String reason,
			@AuthenticationPrincipal LoginUser login, HttpServletRequest request, RedirectAttributes redirect) {
		return run(redirect, "却下しました。", () -> leaveService.reject(id, reason, actor(login), ClientInfo.from(request)));
	}

	private String run(RedirectAttributes redirect, String success, Runnable action) {
		try {
			action.run();
			redirect.addFlashAttribute("message", success);
		} catch (IllegalStateException | IllegalArgumentException e) {
			redirect.addFlashAttribute("error", e.getMessage());
		} catch (ObjectOptimisticLockingFailureException e) {
			redirect.addFlashAttribute("error", "他の操作と重なりました。画面を更新して確認してください。");
		}
		return "redirect:/admin/leaves";
	}

	private Employee actor(LoginUser login) {
		return employeeRepository.findById(login.getEmployeeId()).orElseThrow();
	}
}
