package shift.scheduling.shift_scheduling.event;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/** 起動時に、全員共通の種別が1件も無ければ初期値を登録する。 */
@Component
@RequiredArgsConstructor
public class EventTypeInitializer implements ApplicationRunner {

	private final EventTypeRepository repository;

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (repository.countByEmployeeIdIsNull() > 0) {
			return;
		}
		repository.save(new EventType(null, "ミーティング", "#3b82f6", 1));
		repository.save(new EventType(null, "打ち合わせ", "#8b5cf6", 2));
		repository.save(new EventType(null, "納期", "#ef4444", 3));
		repository.save(new EventType(null, "外出", "#f59e0b", 4));
	}
}
