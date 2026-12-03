package shift.scheduling.shift_scheduling.shift;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.auth.LoginUser;

/** シフト閲覧(全員、F05)。「自分のシフト」と「全員のシフト」をタブで切り替える。読み取り専用。 */
@Controller
@RequestMapping("/shifts")
@RequiredArgsConstructor
public class ShiftViewController {

	private static final String[] WEEKDAYS = { "月", "火", "水", "木", "金", "土", "日" };

	private final ShiftService shiftService;
	private final Clock clock;

	@GetMapping
	public String show(@RequestParam(required = false) String month,
			@RequestParam(required = false, defaultValue = "mine") String view,
			@AuthenticationPrincipal LoginUser login, Model model) {
		YearMonth ym = parse(month);
		boolean all = "all".equals(view);
		model.addAttribute("view", all ? "all" : "mine");
		model.addAttribute("month", ym.toString());
		model.addAttribute("prevMonth", ym.minusMonths(1).toString());
		model.addAttribute("nextMonth", ym.plusMonths(1).toString());
		model.addAttribute("monthLabel", ym.getYear() + "年" + ym.getMonthValue() + "月");
		model.addAttribute("weekdays", WEEKDAYS);
		model.addAttribute("types", shiftService.allTypes());
		model.addAttribute("confirmed", shiftService.status(ym).confirmed());
		model.addAttribute("today", LocalDate.now(clock));
		if (all) {
			model.addAttribute("days", ym.atDay(1).datesUntil(ym.atEndOfMonth().plusDays(1))
					.map(d -> new AdminShiftController.Day(d, d.getDayOfMonth(), WEEKDAYS[d.getDayOfWeek().getValue() - 1],
							d.getDayOfWeek().getValue() >= 6, d.getDayOfWeek().getValue() == 1))
					.toList());
			model.addAttribute("rows", shiftService.rows(ym));
			model.addAttribute("myId", login.getEmployeeId());
		} else {
			model.addAttribute("weeks", calendarWeeks(shiftService.myCells(login.getEmployeeId(), ym), ym));
		}
		return "shifts-view";
	}

	/** 月曜始まりの週ごとの行にする。月の前後は null で埋める。 */
	static List<List<ShiftService.Cell>> calendarWeeks(List<ShiftService.Cell> cells, YearMonth ym) {
		List<List<ShiftService.Cell>> weeks = new ArrayList<>();
		List<ShiftService.Cell> week = new ArrayList<>();
		for (int i = 1; i < ym.atDay(1).getDayOfWeek().getValue(); i++) {
			week.add(null);
		}
		for (ShiftService.Cell c : cells) {
			week.add(c);
			if (week.size() == 7) {
				weeks.add(week);
				week = new ArrayList<>();
			}
		}
		if (!week.isEmpty()) {
			while (week.size() < 7) {
				week.add(null);
			}
			weeks.add(week);
		}
		return weeks;
	}

	private YearMonth parse(String month) {
		try {
			return month == null || month.isBlank() ? YearMonth.now(clock) : YearMonth.parse(month);
		} catch (java.time.format.DateTimeParseException e) {
			return YearMonth.now(clock);
		}
	}
}
