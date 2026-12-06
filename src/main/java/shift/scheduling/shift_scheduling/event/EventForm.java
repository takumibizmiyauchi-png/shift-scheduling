package shift.scheduling.shift_scheduling.event;

import lombok.Getter;
import lombok.Setter;

/** 画面の入力(日時は yyyy-MM-ddTHH:mm の文字列で受け、サービスで検査する)。 */
@Getter
@Setter
public class EventForm {
	private String title;
	private String startAt;
	private String endAt;
	private String visibility = "PRIVATE";
	private Long employeeId;
	private String location;
	private String memo;
	private Long eventTypeId;
}
