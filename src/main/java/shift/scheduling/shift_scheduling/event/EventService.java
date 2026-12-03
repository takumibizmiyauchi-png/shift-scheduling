package shift.scheduling.shift_scheduling.event;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import shift.scheduling.shift_scheduling.employee.Employee;
import shift.scheduling.shift_scheduling.employee.EmployeeRepository;
import shift.scheduling.shift_scheduling.employee.Role;

/** スケジュール登録(F12)。管理者は全員分を登録・編集できる。 */
@Service
@RequiredArgsConstructor
public class EventService {

	public static final int MAX_TITLE = 100;

	private final EventRepository repository;
	private final EmployeeRepository employeeRepository;

	public record View(Event event, String ownerName, boolean editable) {
	}

	/** その月に重なる予定のうち、見られるもの。 */
	@Transactional(readOnly = true)
	public List<View> month(YearMonth month, Employee viewer) {
		List<Event> list = repository.findByStartAtLessThanAndEndAtGreaterThanEqualOrderByStartAtAscIdAsc(
				month.plusMonths(1).atDay(1).atStartOfDay(), month.atDay(1).atStartOfDay());
		Map<Long, String> names = employeeRepository.findAll().stream()
				.collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));
		return list.stream().filter(e -> e.visibleTo(viewer.getId()))
				.map(e -> new View(e, names.getOrDefault(e.getEmployeeId(), "不明"), canEdit(e, viewer))).toList();
	}

	@Transactional(readOnly = true)
	public Event get(Long id, Employee viewer) {
		Event e = repository.findById(id).filter(x -> x.visibleTo(viewer.getId()))
				.orElseThrow(() -> new IllegalArgumentException("予定が見つかりません"));
		return e;
	}

	/** 管理者が持ち主に選べる従業員(有効な人)。 */
	@Transactional(readOnly = true)
	public List<Employee> owners() {
		return employeeRepository.findAllByOrderByDisplayOrderAscIdAsc().stream().filter(Employee::isEnabled).toList();
	}

	@Transactional
	public Event create(EventForm f, Employee actor) {
		Parsed p = parse(f);
		Long owner = ownerOf(f, actor);
		return repository.save(new Event(owner, actor.getId(), p.start, p.end, p.title, p.visibility));
	}

	@Transactional
	public void update(Long id, EventForm f, Employee actor) {
		Event e = get(id, actor);
		requireEditable(e, actor);
		Parsed p = parse(f);
		e.change(p.start, p.end, p.title, p.visibility);
	}

	@Transactional
	public void delete(Long id, Employee actor) {
		Event e = get(id, actor);
		requireEditable(e, actor);
		repository.delete(e);
	}

	public boolean canEdit(Event e, Employee viewer) {
		return e.visibleTo(viewer.getId()) && (viewer.getRole() == Role.ADMIN || e.getEmployeeId().equals(viewer.getId())
				|| e.getCreatedBy().equals(viewer.getId()));
	}

	private void requireEditable(Event e, Employee actor) {
		if (!canEdit(e, actor)) {
			throw new IllegalArgumentException("この予定は変更できません");
		}
	}

	/** 管理者だけが他の人の予定を登録できる。STAFFが持ち主を指定しても自分にする。 */
	private Long ownerOf(EventForm f, Employee actor) {
		if (actor.getRole() != Role.ADMIN || f.getEmployeeId() == null) {
			return actor.getId();
		}
		return employeeRepository.findById(f.getEmployeeId()).filter(Employee::isEnabled)
				.orElseThrow(() -> new IllegalArgumentException("従業員が見つかりません")).getId();
	}

	private record Parsed(String title, LocalDateTime start, LocalDateTime end, EventVisibility visibility) {
	}

	private Parsed parse(EventForm f) {
		String title = f.getTitle() == null ? "" : f.getTitle().trim();
		if (title.isEmpty()) {
			throw new IllegalArgumentException("タイトルを入力してください");
		}
		if (title.length() > MAX_TITLE) {
			throw new IllegalArgumentException("タイトルは" + MAX_TITLE + "文字以内にしてください");
		}
		LocalDateTime start;
		LocalDateTime end;
		try {
			start = LocalDateTime.parse(f.getStartAt());
			end = LocalDateTime.parse(f.getEndAt());
		} catch (DateTimeParseException | NullPointerException ex) {
			throw new IllegalArgumentException("開始と終了の日時を入力してください");
		}
		if (!end.isAfter(start)) {
			throw new IllegalArgumentException("終了は開始より後の日時にしてください");
		}
		EventVisibility v;
		try {
			v = EventVisibility.valueOf(f.getVisibility());
		} catch (IllegalArgumentException | NullPointerException ex) {
			throw new IllegalArgumentException("公開範囲が正しくありません");
		}
		return new Parsed(title, start, end, v);
	}
}
