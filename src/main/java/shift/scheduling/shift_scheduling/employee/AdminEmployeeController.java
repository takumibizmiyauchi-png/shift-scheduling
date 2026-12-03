package shift.scheduling.shift_scheduling.employee;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.auth.AccountLockService;
import shift.scheduling.shift_scheduling.auth.LoginUser;

/**
 * 従業員管理(管理者用)。一覧、登録、編集、有効・無効の切替、ロック解除。
 */
@Controller
@RequestMapping("/admin/employees")
@RequiredArgsConstructor
public class AdminEmployeeController {

	private final EmployeeRepository employeeRepository;
	private final AccountLockService accountLockService;
	private final EmployeeService employeeService;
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

	@GetMapping("/new")
	public String newForm(Model model) {
		EmployeeForm form = new EmployeeForm();
		form.setHireDate(java.time.LocalDate.now(clock));
		form.setDisplayOrder(employeeRepository.findAll().stream().mapToInt(Employee::getDisplayOrder).max().orElse(0) + 1);
		return form(model, form, null);
	}

	@PostMapping
	public String create(@Valid @ModelAttribute("form") EmployeeForm form, BindingResult result,
			Model model, RedirectAttributes redirect) {
		addCustomErrors(form, null, result);
		if (result.hasErrors()) {
			return form(model, form, null);
		}
		employeeService.create(form);
		redirect.addFlashAttribute("message", form.getName().trim() + " さんを登録しました。");
		return "redirect:/admin/employees";
	}

	@GetMapping("/{id}/edit")
	public String editForm(@PathVariable Long id, Model model) {
		return form(model, EmployeeForm.of(employeeService.get(id)), id);
	}

	@PostMapping("/{id}")
	public String update(@PathVariable Long id, @Valid @ModelAttribute("form") EmployeeForm form,
			BindingResult result, Model model, @AuthenticationPrincipal LoginUser actor,
			RedirectAttributes redirect) {
		// 社員IDは変更できない(画面では表示のみ)
		form.setEmployeeCode(employeeService.get(id).getEmployeeCode());
		addCustomErrors(form, id, result);
		if (result.hasErrors()) {
			return form(model, form, id);
		}
		employeeService.update(id, form, actor.getUsername());
		redirect.addFlashAttribute("message", form.getName().trim() + " さんを更新しました。");
		return "redirect:/admin/employees";
	}

	@PostMapping("/{id}/enabled")
	public String toggleEnabled(@PathVariable Long id, @AuthenticationPrincipal LoginUser actor,
			RedirectAttributes redirect) {
		try {
			boolean enabled = employeeService.toggleEnabled(id, actor.getUsername());
			redirect.addFlashAttribute("message", enabled ? "有効にしました。" : "無効にしました。");
		} catch (IllegalStateException ex) {
			redirect.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/admin/employees";
	}

	private String form(Model model, EmployeeForm form, Long editId) {
		model.addAttribute("form", form);
		model.addAttribute("editId", editId);
		model.addAttribute("roles", Role.values());
		return "admin/employee-form";
	}

	private void addCustomErrors(EmployeeForm form, Long editId, BindingResult result) {
		employeeService.validate(form, editId).forEach((field, msg) -> {
			if (!result.hasFieldErrors(field)) {
				result.rejectValue(field, "custom." + field, msg);
			}
		});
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
