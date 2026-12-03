package shift.scheduling.shift_scheduling.shift;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.audit.ClientInfo;
import shift.scheduling.shift_scheduling.auth.LoginUser;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;

/** シフト作成(管理者用、F04)。 */
@Controller
@RequestMapping("/admin/shifts")
@RequiredArgsConstructor
public class AdminShiftController {

	private static final String[] WEEKDAYS = { "月", "火", "水", "木", "金", "土", "日" };

	private final ShiftService shiftService;
	private final EmployeeRepository employeeRepository;
	private final Clock clock;

	/** 日付の見出し。 */
	public record Day(LocalDate date, int day, String weekday, boolean weekend, boolean weekStart) {
	}

	@GetMapping
	public String show(@RequestParam(required = false) String month, Model model) {
		YearMonth ym = parse(month);
		List<Day> days = ym.atDay(1).datesUntil(ym.atEndOfMonth().plusDays(1))
				.map(d -> new Day(d, d.getDayOfMonth(), WEEKDAYS[d.getDayOfWeek().getValue() - 1],
						d.getDayOfWeek().getValue() >= 6, d.getDayOfWeek().getValue() == 1))
				.toList();
		model.addAttribute("month", ym.toString());
		model.addAttribute("prevMonth", ym.minusMonths(1).toString());
		model.addAttribute("nextMonth", ym.plusMonths(1).toString());
		model.addAttribute("monthLabel", ym.getYear() + "年" + ym.getMonthValue() + "月");
		model.addAttribute("days", days);
		model.addAttribute("rows", shiftService.rows(ym));
		model.addAttribute("types", shiftService.activeTypes());
		model.addAttribute("status", shiftService.status(ym));
		return "admin/shifts";
	}

	/** セルの変更(非同期)。shiftTypeId が空なら未入力に戻す。 */
	@PostMapping("/cell")
	@ResponseBody
	public ResponseEntity<Map<String, Object>> change(@RequestParam Long employeeId,
			@RequestParam LocalDate date, @RequestParam(required = false) Long shiftTypeId,
			@AuthenticationPrincipal LoginUser login, HttpServletRequest request) {
		try {
			Employee actor = employeeRepository.findById(login.getEmployeeId()).orElseThrow();
			boolean needReconfirm = shiftService.change(employeeId, date, shiftTypeId, actor, ClientInfo.from(request));
			return ResponseEntity.ok(Map.of("ok", true, "needReconfirm", needReconfirm));
		} catch (IllegalArgumentException e) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", e.getMessage()));
		}
	}

	/** 確定前の休日チェック結果(保存しない)。 */
	@GetMapping("/check")
	@ResponseBody
	public Map<String, Object> check(@RequestParam String month) {
		List<String> warnings = shiftService.checkHolidays(parse(month)).stream()
				.map(HolidayChecker.Warning::message).toList();
		return Map.of("warnings", warnings);
	}

	@PostMapping("/confirm")
	@ResponseBody
	public Map<String, Object> confirm(@RequestParam String month, @AuthenticationPrincipal LoginUser login,
			HttpServletRequest request) {
		Employee actor = employeeRepository.findById(login.getEmployeeId()).orElseThrow();
		List<String> warnings = shiftService.confirm(parse(month), actor, ClientInfo.from(request)).stream()
				.map(HolidayChecker.Warning::message).toList();
		return Map.of("ok", true, "warnings", warnings);
	}

	private YearMonth parse(String month) {
		try {
			return month == null || month.isBlank() ? YearMonth.now(clock) : YearMonth.parse(month);
		} catch (java.time.format.DateTimeParseException e) {
			return YearMonth.now(clock);
		}
	}
}
