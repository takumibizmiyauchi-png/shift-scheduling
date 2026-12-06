package shift.scheduling.shift_scheduling.event;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/** 予定の種別(F16)。全員共通の初期値は変更できず、本人用の種別は本人だけが追加・編集・無効化できる。 */
@Service
@RequiredArgsConstructor
public class EventTypeService {

	public static final int MAX_NAME = 30;
	public static final int MAX_PER_PERSON = 30;
	private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

	private final EventTypeRepository repository;

	/** 本人が見られる種別(全員共通+本人用。無効なものも含む)。 */
	@Transactional(readOnly = true)
	public List<EventType> listFor(Long viewerId) {
		return repository.findByEmployeeIdIsNullOrEmployeeIdOrderByDisplayOrderAscIdAsc(viewerId);
	}

	/** 予定に付けられる種別(有効なもの)。 */
	@Transactional(readOnly = true)
	public List<EventType> activeFor(Long viewerId) {
		return listFor(viewerId).stream().filter(EventType::isActive).toList();
	}

	/** 予定の入力画面の選択肢。有効な種別に加え、いま付いている種別は無効でも(他人用でも)残す。 */
	@Transactional(readOnly = true)
	public List<EventType> optionsFor(Long viewerId, Long currentId) {
		List<EventType> list = new java.util.ArrayList<>(activeFor(viewerId));
		if (currentId != null && list.stream().noneMatch(t -> t.getId().equals(currentId))) {
			repository.findById(currentId).ifPresent(list::add);
		}
		return list;
	}

	@Transactional
	public EventType create(String name, String color, Long ownerId) {
		String n = checkName(name);
		String c = checkColor(color);
		if (repository.countByEmployeeId(ownerId) >= MAX_PER_PERSON) {
			throw new IllegalArgumentException("自分用の種別は" + MAX_PER_PERSON + "件までです");
		}
		int order = (int) repository.countByEmployeeId(ownerId) + 100;
		return repository.save(new EventType(ownerId, n, c, order));
	}

	@Transactional
	public void update(Long id, String name, String color, Long ownerId) {
		EventType t = own(id, ownerId);
		t.change(checkName(name), checkColor(color));
	}

	@Transactional
	public boolean toggleActive(Long id, Long ownerId) {
		EventType t = own(id, ownerId);
		t.changeActive(!t.isActive());
		return t.isActive();
	}

	@Transactional(readOnly = true)
	public EventType getOwn(Long id, Long ownerId) {
		return own(id, ownerId);
	}

	private EventType own(Long id, Long ownerId) {
		EventType t = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("種別が見つかりません"));
		if (t.isShared()) {
			throw new IllegalArgumentException("全員共通の種別は変更できません");
		}
		if (!t.getEmployeeId().equals(ownerId)) {
			throw new IllegalArgumentException("種別が見つかりません");
		}
		return t;
	}

	private static String checkName(String name) {
		String n = name == null ? "" : name.trim();
		if (n.isEmpty()) {
			throw new IllegalArgumentException("種別の名前を入力してください");
		}
		if (n.length() > MAX_NAME) {
			throw new IllegalArgumentException("種別の名前は" + MAX_NAME + "文字以内にしてください");
		}
		return n;
	}

	private static String checkColor(String color) {
		if (color == null || !COLOR.matcher(color).matches()) {
			throw new IllegalArgumentException("色が正しくありません");
		}
		return color.toLowerCase();
	}
}
