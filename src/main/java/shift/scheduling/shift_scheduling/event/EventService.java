package shift.scheduling.shift_scheduling.event;

import java.time.LocalDate;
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
	public static final int MAX_LOCATION = 100;
	public static final int MAX_MEMO = 1000;

	private final EventRepository repository;
	private final EmployeeRepository employeeRepository;
	private final EventTypeRepository typeRepository;

	/** type は種別を付けていない予定では null。 */
	public record View(Event event, String ownerName, boolean editable, EventType type, boolean mine) {
	}

	/** その月に重なる予定のうち、見られるもの。 */
	@Transactional(readOnly = true)
	public List<View> month(YearMonth month, Employee viewer) {
		return range(month.atDay(1).atStartOfDay(), month.plusMonths(1).atDay(1).atStartOfDay(), viewer);
	}

	/** 指定の日(日付が変わるまで)に重なる予定のうち、本人が見られるもの(出勤時の表示、今日の予定用)。 */
	@Transactional(readOnly = true)
	public List<View> day(Long employeeId, LocalDate date) {
		Employee viewer = employeeRepository.findById(employeeId).orElseThrow();
		return range(date.atStartOfDay(), date.plusDays(1).atStartOfDay(), viewer);
	}

	/** from 以上 to 未満に重なる予定のうち、見られるもの。 */
	@Transactional(readOnly = true)
	public List<View> range(LocalDateTime from, LocalDateTime to, Employee viewer) {
		List<Event> list = repository.findByStartAtLessThanAndEndAtGreaterThanEqualOrderByStartAtAscIdAsc(to, from);
		Map<Long, String> names = employeeRepository.findAll().stream()
				.collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));
		Map<Long, EventType> types = typeRepository.findAll().stream()
				.collect(Collectors.toMap(EventType::getId, t -> t));
		return list.stream().filter(e -> e.visibleTo(viewer.getId()))
				.map(e -> new View(e, names.getOrDefault(e.getEmployeeId(), "不明"), canEdit(e, viewer),
						e.getEventTypeId() == null ? null : types.get(e.getEventTypeId()),
						e.getEmployeeId().equals(viewer.getId())))
				.toList();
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
		Event e = new Event(owner, actor.getId(), p.start, p.end, p.title, p.visibility);
		e.change(p.start, p.end, p.title, p.visibility, p.location, p.memo, typeIdFor(f, actor));
		return repository.save(e);
	}

	@Transactional
	public void update(Long id, EventForm f, Employee actor) {
		Event e = get(id, actor);
		requireEditable(e, actor);
		Parsed p = parse(f);
		e.change(p.start, p.end, p.title, p.visibility, p.location, p.memo, typeIdFor(f, actor, e));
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

	/** 登録時: 種別は、本人が使える有効なものだけ付けられる。 */
	private Long typeIdFor(EventForm f, Employee actor) {
		return typeIdFor(f, actor, null);
	}

	/** 編集時: すでに付いている種別は、無効になっていてもそのまま残せる。 */
	private Long typeIdFor(EventForm f, Employee actor, Event current) {
		Long id = f.getEventTypeId();
		if (id == null) {
			return null;
		}
		if (current != null && id.equals(current.getEventTypeId())) {
			return id;
		}
		EventType t = typeRepository.findById(id).filter(x -> x.usableBy(actor.getId()) && x.isActive())
				.orElseThrow(() -> new IllegalArgumentException("種別が正しくありません"));
		return t.getId();
	}

	private record Parsed(String title, LocalDateTime start, LocalDateTime end, EventVisibility visibility,
			String location, String memo) {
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
		String location = blankToNull(f.getLocation());
		if (location != null && location.length() > MAX_LOCATION) {
			throw new IllegalArgumentException("場所は" + MAX_LOCATION + "文字以内にしてください");
		}
		String memo = blankToNull(f.getMemo());
		if (memo != null && memo.length() > MAX_MEMO) {
			throw new IllegalArgumentException("メモは" + MAX_MEMO + "文字以内にしてください");
		}
		return new Parsed(title, start, end, v, location, memo);
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}
}
