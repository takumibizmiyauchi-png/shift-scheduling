package shift.scheduling.shift_scheduling.attendance;

import java.time.Clock;
import java.time.YearMonth;

import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.common.MonthParam;
import shift.scheduling.shift_scheduling.report.MonthlyClosingService;
import shift.scheduling.shift_scheduling.report.MonthlyReportService;

/** 自分の勤務日報(全員、F07)。状態と差戻し理由の確認、コメントを付けた再提出。 */
@Controller
@RequestMapping("/attendances")
@RequiredArgsConstructor
public class AttendanceController {

	private final AttendanceService attendanceService;
	private final MonthlyReportService reportService;
	private final MonthlyClosingService closingService;
	private final Clock clock;

	@GetMapping
	public String list(@RequestParam(required = false) String month, @AuthenticationPrincipal LoginUser login,
			Model model) {
		YearMonth ym = MonthParam.parse(month, clock);
		model.addAttribute("month", ym.toString());
		model.addAttribute("prevMonth", ym.minusMonths(1).toString());
		model.addAttribute("nextMonth", ym.plusMonths(1).toString());
		model.addAttribute("monthLabel", ym.getYear() + "年" + ym.getMonthValue() + "月");
		model.addAttribute("rows", attendanceService.findMine(login.getEmployeeId(), ym));
		MonthlyReportService.Summary sum = reportService.summaryOf(ym, login.getEmployeeId());
		model.addAttribute("total", sum.rows().isEmpty() ? null : sum.rows().get(0));
		model.addAttribute("unapproved", sum.unapprovedCount());
		return "attendances";
	}

	@GetMapping("/{id}")
	public String detail(@PathVariable Long id, @AuthenticationPrincipal LoginUser login, Model model) {
		AttendanceService.View v = own(id, login);
		model.addAttribute("v", v);
		model.addAttribute("closed", closingService.isClosed(YearMonth.from(v.attendance().getWorkDate())));
		model.addAttribute("admin", false);
		return "attendance-detail";
	}

	@PostMapping("/{id}/resubmit")
	public String resubmit(@PathVariable Long id, @RequestParam(required = false) String comment,
			@AuthenticationPrincipal LoginUser login, RedirectAttributes redirect) {
		own(id, login);
		try {
			attendanceService.resubmit(id, login.getEmployeeId(), comment);
			redirect.addFlashAttribute("message", "再提出しました。承認をお待ちください。");
		} catch (IllegalStateException | IllegalArgumentException e) {
			redirect.addFlashAttribute("error", e.getMessage());
		} catch (ObjectOptimisticLockingFailureException e) {
			redirect.addFlashAttribute("error", "他の操作と重なりました。画面を更新して確認してください。");
		}
		return "redirect:/attendances/" + id;
	}

	/** 他人の日報は存在しないものとして扱う(404)。 */
	private AttendanceService.View own(Long id, LoginUser login) {
		AttendanceService.View v;
		try {
			v = attendanceService.get(id);
		} catch (IllegalArgumentException e) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		if (!v.attendance().getEmployeeId().equals(login.getEmployeeId())) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		return v;
	}
}
