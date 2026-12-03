package shift.scheduling.shift_scheduling.shifttype;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/** 勤務形態マスタの操作(F03)。 */
@Service
@RequiredArgsConstructor
public class ShiftTypeService {

	private final ShiftTypeRepository repository;

	@Transactional(readOnly = true)
	public List<ShiftType> findAll() {
		return repository.findAllByOrderByDisplayOrderAscIdAsc();
	}

	@Transactional(readOnly = true)
	public ShiftType get(Long id) {
		return repository.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("勤務形態が見つかりません: " + id));
	}

	/** 入力の組み合わせ(勤務の時刻など)の誤りを返す。問題なければ空。 */
	public static String validateTimes(ShiftTypeForm form) {
		if (form.getCategory() == null || !form.getCategory().hasTime()) {
			return null;
		}
		if (form.getStartTime() == null || form.getEndTime() == null) {
			return "勤務の場合は開始時刻と終了時刻を入力してください";
		}
		return null;
	}

	@Transactional
	public ShiftType create(ShiftTypeForm form) {
		int next = repository.findAll().stream().mapToInt(ShiftType::getDisplayOrder).max().orElse(0) + 1;
		return repository.save(new ShiftType(form.getName().trim(), form.getCategory(), form.getStartTime(),
				form.getEndTime(), form.getBreakMinutes(), form.getColor(), next));
	}

	@Transactional
	public void update(Long id, ShiftTypeForm form) {
		get(id).update(form.getName().trim(), form.getCategory(), form.getStartTime(), form.getEndTime(),
				form.getBreakMinutes(), form.getColor());
	}

	@Transactional
	public void changeActive(Long id, boolean active) {
		get(id).changeActive(active);
	}

	/** 表示順を1つ上(direction=-1)または下(+1)へ動かす。端ならそのまま。 */
	@Transactional
	public void move(Long id, int direction) {
		List<ShiftType> all = repository.findAllByOrderByDisplayOrderAscIdAsc();
		int index = -1;
		for (int i = 0; i < all.size(); i++) {
			if (all.get(i).getId().equals(id)) {
				index = i;
			}
		}
		int target = index + direction;
		if (index < 0 || target < 0 || target >= all.size()) {
			return;
		}
		ShiftType a = all.get(index);
		all.set(index, all.get(target));
		all.set(target, a);
		for (int i = 0; i < all.size(); i++) {
			all.get(i).changeDisplayOrder(i + 1);
		}
	}
}
