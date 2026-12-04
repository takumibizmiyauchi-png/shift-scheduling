package shift.scheduling.shift_scheduling.attendance;

import java.time.Clock;
import java.time.YearMonth;
import java.util.List;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
import shift.scheduling.shift_scheduling.report.MonthlyClosingService;

/** 勤務実績の承認(管理者用、F07)。 */
@Controller
@RequestMapping("/admin/approvals")
@RequiredArgsConstructor
public class AdminApprovalController {

	private final AttendanceService attendanceService;
	private final EmployeeRepository employeeRepository;
	private final MonthlyClosingService closingService;
	private final Clock clock;

	@GetMapping
	public String list(@RequestParam(required = false) String month, @RequestParam(required = false) String status,
			Model model) {
		YearMonth ym = MonthParam.parse(month, clock);
		AttendanceStatus st = parseStatus(status);
		List<AttendanceService.View> rows = attendanceService.findMonth(ym, st);
		model.addAttribute("month", ym.toString());
		model.addAttribute("prevMonth", ym.minusMonths(1).toString());
		model.addAttribute("nextMonth", ym.plusMonths(1).toString());
		model.addAttribute("monthLabel", ym.getYear() + "年" + ym.getMonthValue() + "月");
		model.addAttribute("status", st == null ? "" : st.name());
		model.addAttribute("statuses", AttendanceStatus.values());
		model.addAttribute("rows", rows);
		model.addAttribute("closed", closingService.isClosed(ym));
		model.addAttribute("pendingTotal", attendanceService.pendingCount());
		return "admin/approvals";
	}

	@GetMapping("/{id}")
	public String detail(@PathVariable Long id, Model model) {
		AttendanceService.View v = attendanceService.get(id);
		model.addAttribute("v", v);
		model.addAttribute("closed", closingService.isClosed(YearMonth.from(v.attendance().getWorkDate())));
		model.addAttribute("edits", attendanceService.edits(id));
		model.addAttribute("admin", true);
		return "attendance-detail";
	}

	@GetMapping("/{id}/edit")
	public String editForm(@PathVariable Long id, Model model) {
		AttendanceService.View v = attendanceService.get(id);
		model.addAttribute("v", v);
		model.addAttribute("clockIn", v.attendance().getClockInAt() == null ? "" : v.attendance().getClockInAt().format(INPUT));
		model.addAttribute("clockOut", v.attendance().getClockOutAt() == null ? "" : v.attendance().getClockOutAt().format(INPUT));
		return "admin/attendance-edit";
	}

	@PostMapping("/{id}/edit")
	public String edit(@PathVariable Long id, @RequestParam(required = false) String clockIn,
			@RequestParam(required = false) String clockOut, @RequestParam(required = false) String reason,
			@AuthenticationPrincipal LoginUser login, HttpServletRequest request, RedirectAttributes redirect) {
		try {
			attendanceService.editTimes(id, parse(clockIn), parse(clockOut), reason, actor(login), ClientInfo.from(request));
			redirect.addFlashAttribute("message", "打刻を修正しました(承認待ちに戻りました)。");
			return "redirect:/admin/approvals/" + id;
		} catch (IllegalStateException | IllegalArgumentException | java.time.format.DateTimeParseException e) {
			redirect.addFlashAttribute("error", e instanceof java.time.format.DateTimeParseException ? "時刻の形式が正しくありません" : e.getMessage());
			return "redirect:/admin/approvals/" + id + "/edit";
		} catch (ObjectOptimisticLockingFailureException e) {
			redirect.addFlashAttribute("error", "他の操作と重なりました。画面を更新して確認してください。");
			return "redirect:/admin/approvals/" + id + "/edit";
		}
	}

	private static final java.time.format.DateTimeFormatter INPUT = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

	private static java.time.LocalDateTime parse(String text) {
		return text == null || text.isBlank() ? null : java.time.LocalDateTime.parse(text);
	}

	@PostMapping("/{id}/approve")
	public String approve(@PathVariable Long id, @AuthenticationPrincipal LoginUser login,
			HttpServletRequest request, RedirectAttributes redirect) {
		return run(id, redirect, "承認しました。",
				() -> attendanceService.approve(id, actor(login), ClientInfo.from(request)));
	}

	@PostMapping("/{id}/reject")
	public String reject(@PathVariable Long id, @RequestParam(required = false) String reason,
			@AuthenticationPrincipal LoginUser login, HttpServletRequest request, RedirectAttributes redirect) {
		return run(id, redirect, "差し戻しました。",
				() -> attendanceService.reject(id, reason, actor(login), ClientInfo.from(request)));
	}

	@PostMapping("/{id}/cancel")
	public String cancel(@PathVariable Long id, @AuthenticationPrincipal LoginUser login,
			HttpServletRequest request, RedirectAttributes redirect) {
		return run(id, redirect, "承認を取り消しました(承認待ちに戻りました)。",
				() -> attendanceService.cancelApproval(id, actor(login), ClientInfo.from(request)));
	}

	@PostMapping("/bulk")
	public String bulk(@RequestParam(required = false) List<Long> ids, @RequestParam(required = false) String month,
			@RequestParam(required = false) String status, @AuthenticationPrincipal LoginUser login,
			HttpServletRequest request, RedirectAttributes redirect) {
		if (ids == null || ids.isEmpty()) {
			redirect.addFlashAttribute("error", "承認する日報を選んでください。");
		} else {
			try {
				AttendanceService.BulkResult r = attendanceService.bulkApprove(ids, actor(login), ClientInfo.from(request));
				String msg = r.approved() + "件を承認しました。";
				if (r.skipped() > 0) {
					msg += "警告があるなど対象外の" + r.skipped() + "件は承認していません(1件ずつ確認してください)。";
				}
				redirect.addFlashAttribute("message", msg);
			} catch (ObjectOptimisticLockingFailureException e) {
				redirect.addFlashAttribute("error", "他の操作と重なりました。画面を更新して確認してください。");
			}
		}
		return "redirect:/admin/approvals?month=" + (month == null ? "" : month) + "&status=" + (status == null ? "" : status);
	}

	private String run(Long id, RedirectAttributes redirect, String success, Runnable action) {
		try {
			action.run();
			redirect.addFlashAttribute("message", success);
		} catch (IllegalStateException | IllegalArgumentException e) {
			redirect.addFlashAttribute("error", e.getMessage());
		} catch (ObjectOptimisticLockingFailureException e) {
			redirect.addFlashAttribute("error", "他の操作と重なりました。画面を更新して確認してください。");
		}
		return "redirect:/admin/approvals/" + id;
	}

	private Employee actor(LoginUser login) {
		return employeeRepository.findById(login.getEmployeeId()).orElseThrow();
	}

	private static AttendanceStatus parseStatus(String status) {
		try {
			return status == null || status.isBlank() ? null : AttendanceStatus.valueOf(status);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
