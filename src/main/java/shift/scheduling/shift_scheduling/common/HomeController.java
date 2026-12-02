package shift.scheduling.shift_scheduling.common;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * ログイン後の入口(ホーム)。
 */
@Controller
public class HomeController {

	@GetMapping("/")
	public String root() {
		return "redirect:/home";
	}

	@GetMapping("/home")
	public String home() {
		return "home";
	}
}
