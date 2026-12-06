package shift.scheduling.shift_scheduling.timerecord;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.event.EventService;

/** 出勤登録(全員、スマホ対応、F06)。 */
@Controller
@RequestMapping("/clock")
@RequiredArgsConstructor
public class ClockController {

	private final ClockService clockService;
	private final EventService eventService;
	private final Clock clock;

	@GetMapping
	public String show(@AuthenticationPrincipal LoginUser login, Model model) {
		model.addAttribute("status", clockService.status(login.getEmployeeId()));
		model.addAttribute("now", LocalDateTime.now(clock));
		// 出勤中は、その日の予定を画面に表示する(F17)
		model.addAttribute("todayEvents", eventService.day(login.getEmployeeId(), LocalDate.now(clock)));
		return "clock";
	}

	@PostMapping("/in")
	public String clockIn(@AuthenticationPrincipal LoginUser login, HttpServletRequest request,
			RedirectAttributes redirect) {
		return perform(redirect, "出勤を記録しました。", () -> clockService.clockIn(login.getEmployeeId(), ClientInfo.from(request)));
	}

	@PostMapping("/out")
	public String clockOut(@AuthenticationPrincipal LoginUser login, HttpServletRequest request,
			RedirectAttributes redirect) {
		return perform(redirect, "退勤を記録しました。お疲れさまでした。", () -> clockService.clockOut(login.getEmployeeId(), ClientInfo.from(request)));
	}

	private String perform(RedirectAttributes redirect, String success, Runnable action) {
		try {
			action.run();
			redirect.addFlashAttribute("message", success);
		} catch (IllegalStateException e) {
			redirect.addFlashAttribute("error", e.getMessage());
		} catch (DataIntegrityViolationException e) {
			// 二重押しなどで同時に同じ打刻が来た場合
			redirect.addFlashAttribute("error", "既に記録されています。画面を更新して確認してください。");
		}
		return "redirect:/clock";
	}
}
