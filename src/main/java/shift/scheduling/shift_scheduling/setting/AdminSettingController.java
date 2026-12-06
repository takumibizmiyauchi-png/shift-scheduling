package shift.scheduling.shift_scheduling.setting;

import java.util.HashMap;
import java.util.Map;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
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

/** 設定画面(管理者用)。 */
@Controller
@RequestMapping("/admin/settings")
@RequiredArgsConstructor
public class AdminSettingController {

	private final SettingService settingService;
	private final EmployeeRepository employeeRepository;

	@GetMapping
	public String show(Model model) {
		model.addAttribute("rows", settingService.rows());
		model.addAttribute("errors", Map.of());
		model.addAttribute("inputs", Map.of());
		return "admin/settings";
	}

	@PostMapping
	public String save(@RequestParam Map<String, String> params, @AuthenticationPrincipal LoginUser login,
			HttpServletRequest request, Model model, RedirectAttributes redirect) {
		Employee actor = employeeRepository.findById(login.getEmployeeId()).orElseThrow();
		Map<String, String> input = new HashMap<>();
		for (SettingKey k : SettingKey.values()) {
			if (params.containsKey(k.key())) {
				input.put(k.key(), params.get(k.key()));
			}
		}
		Map<String, String> errors = settingService.update(input, actor, ClientInfo.from(request));
		if (!errors.isEmpty()) {
			model.addAttribute("rows", settingService.rows());
			model.addAttribute("errors", errors);
			model.addAttribute("inputs", input);
			return "admin/settings";
		}
		redirect.addFlashAttribute("message", "設定を保存しました。");
		return "redirect:/admin/settings";
	}
}
