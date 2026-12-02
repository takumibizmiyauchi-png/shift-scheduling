package shift.scheduling.shift_scheduling.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 認証と URL ごとの権限(F01、要件定義書 2.2)。
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

	public static final String USERNAME_PARAMETER = "employeeCode";

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	/** 開発用:H2 コンソールはログイン不要で開けるようにする(本番では無効)。 */
	@Bean
	@Order(1)
	@Profile("dev")
	public SecurityFilterChain h2ConsoleFilterChain(HttpSecurity http) throws Exception {
		http.securityMatcher("/h2-console/**")
				.authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
				.csrf(csrf -> csrf.disable())
				.headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()));
		return http.build();
	}

	@Bean
	@Order(2)
	public SecurityFilterChain appFilterChain(HttpSecurity http, LoginSuccessHandler successHandler,
			LoginFailureHandler failureHandler) throws Exception {
		http.authorizeHttpRequests(auth -> auth
				.requestMatchers("/login", "/css/**", "/error").permitAll()
				.requestMatchers("/admin/**").hasRole("ADMIN")
				.anyRequest().authenticated())
				.formLogin(form -> form
						.loginPage("/login")
						.usernameParameter(USERNAME_PARAMETER)
						.passwordParameter("password")
						.successHandler(successHandler)
						.failureHandler(failureHandler)
						.permitAll())
				.logout(logout -> logout
						.logoutSuccessUrl("/login?logout")
						.permitAll());
		return http.build();
	}
}
