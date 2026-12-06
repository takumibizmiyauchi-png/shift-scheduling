package shift.scheduling.shift_scheduling.event;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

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
import shift.scheduling.shift_scheduling.shift.ShiftService;

/** スケジュール(全員、F12)。 */
@Controller
@RequestMapping("/events")
@RequiredArgsConstructor
public class EventController {

	private static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

	private final EventService eventService;
	private final EventTypeService typeService;
	private final EmployeeRepository employeeRepository;
	private final ShiftService shiftService;
	private final Clock clock;

	@GetMapping
	public String list(@RequestParam(required = false) String month, @AuthenticationPrincipal LoginUser login, Model model) {
		YearMonth ym = MonthParam.parse(month, clock);
		model.addAttribute("month", ym.toString());
		model.addAttribute("prevMonth", ym.minusMonths(1).toString());
		model.addAttribute("nextMonth", ym.plusMonths(1).toString());
		model.addAttribute("monthLabel", ym.getYear() + "年" + ym.getMonthValue() + "月");
		List<EventService.View> rows = eventService.month(ym, actor(login));
		ShiftService.ConfirmationStatus confirmation = shiftService.status(ym);
		model.addAttribute("rows", rows);
		model.addAttribute("confirmation", confirmation);
		model.addAttribute("weeks", weeks(ym, rows,
				confirmation.confirmed() ? shiftService.myCells(login.getEmployeeId(), ym) : List.of()));
		LocalDate today = LocalDate.now(clock);
		model.addAttribute("today", today);
		// 本日と今週(月曜始まり)の予定。月をまたぐ週は、この画面の月と関係なく表示する
		LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		List<EventService.View> weekRows = eventService.range(monday.atStartOfDay(),
				monday.plusDays(7).atStartOfDay(), actor(login));
		model.addAttribute("todayEvents", overlapping(weekRows, today));
		List<Day> weekDays = new ArrayList<>();
		for (int i = 0; i < 7; i++) {
			weekDays.add(new Day(monday.plusDays(i), null, overlapping(weekRows, monday.plusDays(i))));
		}
		model.addAttribute("weekDays", weekDays);
		return "events";
	}

	/** その日に重なる予定。 */
	private static List<EventService.View> overlapping(List<EventService.View> events, LocalDate date) {
		return events.stream().filter(v -> v.event().getStartAt().isBefore(date.plusDays(1).atStartOfDay())
				&& v.event().getEndAt().isAfter(date.atStartOfDay())).toList();
	}

	/** カレンダーの1日分。shift は、確定した月の自分のシフトが入っている日だけ。 */
	public record Day(LocalDate date, ShiftService.Cell shift, List<EventService.View> events) {
	}

	/** 月曜始まりの週ごとの行。月の前後は null で埋める。日をまたぐ予定は、重なるすべての日に出す。 */
	private static List<List<Day>> weeks(YearMonth ym, List<EventService.View> events, List<ShiftService.Cell> cells) {
		Map<LocalDate, ShiftService.Cell> shifts = cells.stream().filter(c -> c.employed() && !c.label().isEmpty())
				.collect(Collectors.toMap(ShiftService.Cell::date, Function.identity()));
		List<Day> days = new ArrayList<>();
		for (int i = 1; i < ym.atDay(1).getDayOfWeek().getValue(); i++) {
			days.add(null);
		}
		for (LocalDate d = ym.atDay(1); !d.isAfter(ym.atEndOfMonth()); d = d.plusDays(1)) {
			LocalDate date = d;
			days.add(new Day(date, shifts.get(date), overlapping(events, date)));
		}
		while (days.size() % 7 != 0) {
			days.add(null);
		}
		List<List<Day>> weeks = new ArrayList<>();
		for (int i = 0; i < days.size(); i += 7) {
			weeks.add(days.subList(i, i + 7));
		}
		return weeks;
	}

	@GetMapping("/new")
	public String newForm(@RequestParam(required = false) String date, @AuthenticationPrincipal LoginUser login, Model model) {
		EventForm f = new EventForm();
		String now = java.time.LocalDateTime.now(clock).withMinute(0).withSecond(0).withNano(0).format(INPUT);
		java.time.LocalDateTime start = java.time.LocalDateTime.parse(now);
		// カレンダーの日付から来たときは、その日の9時にする
		if (date != null) {
			try {
				start = LocalDate.parse(date).atTime(9, 0);
			} catch (DateTimeParseException e) {
				// 不正な日付は無視して現在の時刻を使う
			}
		}
		f.setStartAt(start.format(INPUT));
		f.setEndAt(start.plusHours(1).format(INPUT));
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
		f.setLocation(e.getLocation());
		f.setMemo(e.getMemo());
		f.setEventTypeId(e.getEventTypeId());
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
		model.addAttribute("eventTypes", typeService.optionsFor(login.getEmployeeId(), f.getEventTypeId()));
		boolean admin = actor(login).getRole() == Role.ADMIN;
		model.addAttribute("owners", admin ? eventService.owners() : java.util.List.of());
		return "event-form";
	}

	private Employee actor(LoginUser login) {
		return employeeRepository.findById(login.getEmployeeId()).orElseThrow();
	}
}
