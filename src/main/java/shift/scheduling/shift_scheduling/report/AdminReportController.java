package shift.scheduling.shift_scheduling.report;

import java.time.Clock;
import java.time.YearMonth;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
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
import shift.scheduling.shift_scheduling.common.MonthParam;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;

/** 月次集計・CSV出力・月次の締め(管理者用、F08/F10/F14)。 */
@Controller
@RequestMapping("/admin/reports")
@RequiredArgsConstructor
public class AdminReportController {

	private final MonthlyReportService reportService;
	private final MonthlyClosingService closingService;
	private final EmployeeRepository employeeRepository;
	private final Clock clock;

	@GetMapping
	public String show(@RequestParam(required = false) String month, Model model) {
		YearMonth ym = MonthParam.parse(month, clock);
		MonthlyReportService.Summary summary = reportService.summary(ym);
		model.addAttribute("month", ym.toString());
		model.addAttribute("prevMonth", ym.minusMonths(1).toString());
		model.addAttribute("nextMonth", ym.plusMonths(1).toString());
		model.addAttribute("monthLabel", ym.getYear() + "年" + ym.getMonthValue() + "月");
		model.addAttribute("summary", summary);
		model.addAttribute("closed", closingService.isClosed(ym));
		model.addAttribute("history", closingService.history(ym));
		return "admin/reports";
	}

	@GetMapping("/csv")
	public Object csv(@RequestParam(required = false) String month, @AuthenticationPrincipal LoginUser login,
			HttpServletRequest request, RedirectAttributes redirect) {
		YearMonth ym = MonthParam.parse(month, clock);
		try {
			byte[] body = reportService.exportCsv(ym, actor(login), ClientInfo.from(request));
			return ResponseEntity.ok()
					.header(HttpHeaders.CONTENT_DISPOSITION,
							ContentDisposition.attachment().filename("attendance-" + ym + ".csv").build().toString())
					.contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
					.body(body);
		} catch (IllegalStateException e) {
			redirect.addFlashAttribute("error", e.getMessage());
			return "redirect:/admin/reports?month=" + ym;
		}
	}

	@PostMapping("/close")
	public String close(@RequestParam(required = false) String month, @AuthenticationPrincipal LoginUser login,
			HttpServletRequest request, RedirectAttributes redirect) {
		YearMonth ym = MonthParam.parse(month, clock);
		try {
			closingService.close(ym, actor(login), ClientInfo.from(request));
			redirect.addFlashAttribute("message", "締めました。この月の日報は変更できません。");
		} catch (IllegalStateException e) {
			redirect.addFlashAttribute("error", e.getMessage());
		}
		return "redirect:/admin/reports?month=" + ym;
	}

	@PostMapping("/reopen")
	public String reopen(@RequestParam(required = false) String month, @RequestParam(required = false) String reason,
			@AuthenticationPrincipal LoginUser login, HttpServletRequest request, RedirectAttributes redirect) {
		YearMonth ym = MonthParam.parse(month, clock);
		try {
			closingService.reopen(ym, reason, actor(login), ClientInfo.from(request));
			redirect.addFlashAttribute("message", "締めを取り消しました。");
		} catch (IllegalStateException | IllegalArgumentException e) {
			redirect.addFlashAttribute("error", e.getMessage());
		} catch (ObjectOptimisticLockingFailureException e) {
			redirect.addFlashAttribute("error", "他の操作と重なりました。画面を更新して確認してください。");
		}
		return "redirect:/admin/reports?month=" + ym;
	}

	private Employee actor(LoginUser login) {
		return employeeRepository.findById(login.getEmployeeId()).orElseThrow();
	}
}
