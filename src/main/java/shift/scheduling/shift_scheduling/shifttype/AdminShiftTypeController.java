package shift.scheduling.shift_scheduling.shifttype;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** 勤務形態管理(管理者用、F03)。 */
@Controller
@RequestMapping("/admin/shift-types")
@RequiredArgsConstructor
public class AdminShiftTypeController {

	private final ShiftTypeService service;

	@GetMapping
	public String list(Model model) {
		model.addAttribute("shiftTypes", service.findAll());
		return "admin/shift-types";
	}

	@GetMapping("/new")
	public String newForm(Model model) {
		model.addAttribute("form", new ShiftTypeForm());
		model.addAttribute("editId", null);
		addOptions(model);
		return "admin/shift-type-form";
	}

	@PostMapping
	public String create(@Valid @ModelAttribute("form") ShiftTypeForm form, BindingResult result,
			Model model, RedirectAttributes redirect) {
		checkTimes(form, result);
		if (result.hasErrors()) {
			model.addAttribute("editId", null);
			addOptions(model);
			return "admin/shift-type-form";
		}
		service.create(form);
		redirect.addFlashAttribute("message", "勤務形態「" + form.getName().trim() + "」を登録しました。");
		return "redirect:/admin/shift-types";
	}

	@GetMapping("/{id}/edit")
	public String editForm(@PathVariable Long id, Model model) {
		model.addAttribute("form", ShiftTypeForm.of(service.get(id)));
		model.addAttribute("editId", id);
		addOptions(model);
		return "admin/shift-type-form";
	}

	@PostMapping("/{id}")
	public String update(@PathVariable Long id, @Valid @ModelAttribute("form") ShiftTypeForm form,
			BindingResult result, Model model, RedirectAttributes redirect) {
		checkTimes(form, result);
		if (result.hasErrors()) {
			model.addAttribute("editId", id);
			addOptions(model);
			return "admin/shift-type-form";
		}
		service.update(id, form);
		redirect.addFlashAttribute("message", "勤務形態「" + form.getName().trim() + "」を更新しました。");
		return "redirect:/admin/shift-types";
	}

	@PostMapping("/{id}/active")
	public String toggleActive(@PathVariable Long id, RedirectAttributes redirect) {
		boolean next = !service.get(id).isActive();
		service.changeActive(id, next);
		redirect.addFlashAttribute("message", next ? "有効にしました。" : "無効にしました。");
		return "redirect:/admin/shift-types";
	}

	@PostMapping("/{id}/up")
	public String up(@PathVariable Long id) {
		service.move(id, -1);
		return "redirect:/admin/shift-types";
	}

	@PostMapping("/{id}/down")
	public String down(@PathVariable Long id) {
		service.move(id, 1);
		return "redirect:/admin/shift-types";
	}

	private void checkTimes(ShiftTypeForm form, BindingResult result) {
		String error = ShiftTypeService.validateTimes(form);
		if (error != null) {
			result.rejectValue("startTime", "times.required", error);
		}
	}

	private void addOptions(Model model) {
		model.addAttribute("categories", ShiftCategory.values());
	}
}
