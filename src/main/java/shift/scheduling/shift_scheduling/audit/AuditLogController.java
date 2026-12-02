package shift.scheduling.shift_scheduling.audit;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import lombok.RequiredArgsConstructor;

/**
 * 監査ログの閲覧(管理者用)。
 */
@Controller
@RequiredArgsConstructor
public class AuditLogController {

	private final AuditLogService auditLogService;

	@GetMapping("/admin/audit-logs")
	public String list(@RequestParam(required = false) String code,
			@RequestParam(required = false) AuditAction action,
			@RequestParam(defaultValue = "0") int page,
			Model model) {
		model.addAttribute("logs", auditLogService.search(code, action, page));
		model.addAttribute("code", code);
		model.addAttribute("action", action);
		model.addAttribute("actions", AuditAction.values());
		return "admin/audit-logs";
	}
}
