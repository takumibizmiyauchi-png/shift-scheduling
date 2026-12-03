package shift.scheduling.shift_scheduling.shifttype;

import java.time.LocalTime;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * 起動時に、勤務形態が1件も無ければ初期データを登録する。
 * 休憩は要件定義書の表の仮置き値(未決事項)。
 */
@Component
@RequiredArgsConstructor
public class ShiftTypeInitializer implements ApplicationRunner {

	private final ShiftTypeRepository repository;

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (repository.count() > 0) {
			return;
		}
		repository.save(new ShiftType("通常", ShiftCategory.WORK, LocalTime.of(8, 0), LocalTime.of(17, 0), 60, "#4f86c6", 1));
		repository.save(new ShiftType("早番", ShiftCategory.WORK, LocalTime.of(5, 0), LocalTime.of(12, 0), 45, "#f0a030", 2));
		repository.save(new ShiftType("遅番", ShiftCategory.WORK, LocalTime.of(12, 0), LocalTime.of(20, 0), 60, "#8e6bbf", 3));
		repository.save(new ShiftType("夜勤", ShiftCategory.WORK, LocalTime.of(20, 0), LocalTime.of(5, 0), 60, "#34495e", 4));
		repository.save(new ShiftType("休日", ShiftCategory.DAY_OFF, null, null, 0, "#9ca3af", 5));
		repository.save(new ShiftType("有給", ShiftCategory.PAID_LEAVE, null, null, 0, "#3aa17e", 6));
	}
}
