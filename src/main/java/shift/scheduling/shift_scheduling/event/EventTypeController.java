package shift.scheduling.shift_scheduling.event;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.auth.LoginUser;

/** 予定の種別の管理(全員。自分用の種別だけ追加・編集・無効化できる、F16)。 */
@Controller
@RequestMapping("/events/types")
@RequiredArgsConstructor
public class EventTypeController {

	private final EventTypeService service;

	@GetMapping
	public String list(@AuthenticationPrincipal LoginUser login, Model model) {
		model.addAttribute("types", service.listFor(login.getEmployeeId()));
		return "event-types";
	}

	@PostMapping
	public String create(@RequestParam String name, @RequestParam String color,
			@AuthenticationPrincipal LoginUser login, RedirectAttributes redirect) {
		return run(redirect, "種別を追加しました。", () -> service.create(name, color, login.getEmployeeId()));
	}

	@PostMapping("/{id}")
	public String update(@PathVariable Long id, @RequestParam String name, @RequestParam String color,
			@AuthenticationPrincipal LoginUser login, RedirectAttributes redirect) {
		return run(redirect, "種別を更新しました。", () -> service.update(id, name, color, login.getEmployeeId()));
	}

	@PostMapping("/{id}/active")
	public String toggle(@PathVariable Long id, @AuthenticationPrincipal LoginUser login, RedirectAttributes redirect) {
		return run(redirect, "種別の有効・無効を切り替えました。", () -> service.toggleActive(id, login.getEmployeeId()));
	}

	private String run(RedirectAttributes redirect, String success, Runnable action) {
		try {
			action.run();
			redirect.addFlashAttribute("message", success);
		} catch (IllegalArgumentException e) {
			redirect.addFlashAttribute("error", e.getMessage());
		}
		return "redirect:/events/types";
	}
}
