package shift.scheduling.shift_scheduling.event;

import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.common.MonthParam;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.employee.Role;

/** スケジュール(全員、F12)。 */
@Controller
@RequestMapping("/events")
@RequiredArgsConstructor
public class EventController {

	private static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

	private final EventService eventService;
	private final EmployeeRepository employeeRepository;
	private final Clock clock;

	@GetMapping
	public String list(@RequestParam(required = false) String month, @AuthenticationPrincipal LoginUser login, Model model) {
		YearMonth ym = MonthParam.parse(month, clock);
		model.addAttribute("month", ym.toString());
		model.addAttribute("prevMonth", ym.minusMonths(1).toString());
		model.addAttribute("nextMonth", ym.plusMonths(1).toString());
		model.addAttribute("monthLabel", ym.getYear() + "年" + ym.getMonthValue() + "月");
		model.addAttribute("rows", eventService.month(ym, actor(login)));
		return "events";
	}

	@GetMapping("/new")
	public String newForm(@AuthenticationPrincipal LoginUser login, Model model) {
		EventForm f = new EventForm();
		String now = java.time.LocalDateTime.now(clock).withMinute(0).withSecond(0).withNano(0).format(INPUT);
		f.setStartAt(now);
		f.setEndAt(java.time.LocalDateTime.parse(now).plusHours(1).format(INPUT));
		f.setEmployeeId(login.getEmployeeId());
		return form(model, f, null, login);
	}

	@PostMapping
	public String create(@ModelAttribute EventForm form, @AuthenticationPrincipal LoginUser login, Model model,
			RedirectAttributes redirect) {
		try {
			eventService.create(form, actor(login));
			redirect.addFlashAttribute("message", "予定を登録しました。");
			return "redirect:/events?month=" + form.getStartAt().substring(0, 7);
		} catch (IllegalArgumentException e) {
			model.addAttribute("error", e.getMessage());
			return form(model, form, null, login);
		}
	}

	@GetMapping("/{id}/edit")
	public String editForm(@PathVariable Long id, @AuthenticationPrincipal LoginUser login, Model model) {
		Event e = eventService.get(id, actor(login));
		EventForm f = new EventForm();
		f.setTitle(e.getTitle());
		f.setStartAt(e.getStartAt().format(INPUT));
		f.setEndAt(e.getEndAt().format(INPUT));
		f.setVisibility(e.getVisibility().name());
		f.setEmployeeId(e.getEmployeeId());
		return form(model, f, id, login);
	}

	@PostMapping("/{id}")
	public String update(@PathVariable Long id, @ModelAttribute EventForm form, @AuthenticationPrincipal LoginUser login,
			Model model, RedirectAttributes redirect) {
		try {
			eventService.update(id, form, actor(login));
			redirect.addFlashAttribute("message", "予定を更新しました。");
			return "redirect:/events?month=" + form.getStartAt().substring(0, 7);
		} catch (IllegalArgumentException e) {
			model.addAttribute("error", e.getMessage());
			return form(model, form, id, login);
		}
	}

	@PostMapping("/{id}/delete")
	public String delete(@PathVariable Long id, @AuthenticationPrincipal LoginUser login, RedirectAttributes redirect) {
		try {
			eventService.delete(id, actor(login));
			redirect.addFlashAttribute("message", "予定を削除しました。");
		} catch (IllegalArgumentException e) {
			redirect.addFlashAttribute("error", e.getMessage());
		}
		return "redirect:/events";
	}

	private String form(Model model, EventForm f, Long editId, LoginUser login) {
		model.addAttribute("form", f);
		model.addAttribute("editId", editId);
		model.addAttribute("visibilities", EventVisibility.values());
		boolean admin = actor(login).getRole() == Role.ADMIN;
		model.addAttribute("owners", admin ? eventService.owners() : java.util.List.of());
		return "event-form";
	}

	private Employee actor(LoginUser login) {
		return employeeRepository.findById(login.getEmployeeId()).orElseThrow();
	}
}
