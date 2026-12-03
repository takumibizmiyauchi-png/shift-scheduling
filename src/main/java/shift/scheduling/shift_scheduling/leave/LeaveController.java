package shift.scheduling.shift_scheduling.leave;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.auth.LoginUser;

/** 有給申請(全員、F11)。 */
@Controller
@RequestMapping("/leaves")
@RequiredArgsConstructor
public class LeaveController {

	private final LeaveService leaveService;

	@GetMapping
	public String list(@AuthenticationPrincipal LoginUser login, Model model) {
		model.addAttribute("rows", leaveService.mine(login.getEmployeeId()));
		return "leaves";
	}

	@GetMapping("/new")
	public String form(Model model) {
		model.addAttribute("types", LeaveType.values());
		return "leave-form";
	}

	@PostMapping
	public String apply(@RequestParam(required = false) String startDate, @RequestParam(required = false) String endDate,
			@RequestParam(required = false) LeaveType leaveType, @RequestParam(required = false) String comment,
			@AuthenticationPrincipal LoginUser login, Model model, RedirectAttributes redirect) {
		try {
			LocalDate start = parse(startDate);
			LocalDate end = endDate == null || endDate.isBlank() ? start : parse(endDate);
			leaveService.apply(login.getEmployeeId(), start, end, leaveType, comment);
			redirect.addFlashAttribute("message", "申請しました。承認をお待ちください。");
			return "redirect:/leaves";
		} catch (IllegalArgumentException | DateTimeParseException e) {
			model.addAttribute("error", e instanceof DateTimeParseException ? "日付の形式が正しくありません" : e.getMessage());
			model.addAttribute("types", LeaveType.values());
			model.addAttribute("startDate", startDate);
			model.addAttribute("endDate", endDate);
			model.addAttribute("leaveType", leaveType == null ? null : leaveType.name());
			model.addAttribute("comment", comment);
			return "leave-form";
		}
	}

	private static LocalDate parse(String s) {
		return s == null || s.isBlank() ? null : LocalDate.parse(s);
	}
}
