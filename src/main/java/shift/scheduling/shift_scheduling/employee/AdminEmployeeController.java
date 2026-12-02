package shift.scheduling.shift_scheduling.employee;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.auth.AccountLockService;
import shift.scheduling.shift_scheduling.auth.LoginUser;

/**
 * 従業員管理(管理者用)。開発手順1では一覧とロック解除のみ。登録・編集は開発手順2で追加する。
 */
@Controller
@RequestMapping("/admin/employees")
@RequiredArgsConstructor
public class AdminEmployeeController {

	private final EmployeeRepository employeeRepository;
	private final AccountLockService accountLockService;
	private final Clock clock;

	@GetMapping
	public String list(Model model) {
		LocalDateTime now = LocalDateTime.now(clock);
		List<EmployeeRow> rows = employeeRepository.findAllByOrderByDisplayOrderAscIdAsc().stream()
				.map(e -> EmployeeRow.of(e, now))
				.toList();
		model.addAttribute("employees", rows);
		return "admin/employees";
	}

	@PostMapping("/{id}/unlock")
	public String unlock(@PathVariable Long id, @AuthenticationPrincipal LoginUser actor,
			HttpServletRequest request, RedirectAttributes redirect) {
		String name = accountLockService.unlock(id, actor.getUsername(), ClientInfo.from(request));
		redirect.addFlashAttribute("message", name + " さんのロックを解除しました。");
		return "redirect:/admin/employees";
	}

	/** 一覧の1行分の表示データ。 */
	public record EmployeeRow(Long id, String employeeCode, String name, String roleLabel,
			boolean enabled, boolean locked, LocalDateTime lockedUntil, int failedLoginCount) {

		static EmployeeRow of(Employee e, LocalDateTime now) {
			return new EmployeeRow(e.getId(), e.getEmployeeCode(), e.getName(), e.getRole().getLabel(),
					e.isEnabled(), e.isLockedAt(now), e.getLockedUntil(), e.getFailedLoginCount());
		}
	}
}
