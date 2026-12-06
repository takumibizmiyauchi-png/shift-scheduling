package shift.scheduling.shift_scheduling.migration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 本番用の表作成(db/migration の SQL)が、エンティティの定義と食い違っていないかを確認する。
 * Flyway で表を作り、Hibernate の検証(validate)で列・型の不一致を検出する。
 * 本物の PostgreSQL ではなく、PostgreSQL 互換モードの H2 を使う簡易確認。
 */
@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:flywaytest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
		"spring.flyway.enabled=true",
		"spring.jpa.hibernate.ddl-auto=validate"
})
class FlywayMigrationTest {

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("Flyway の表作成SQLがエンティティと一致して起動できる")
	void migrationMatchesEntities() {
		Integer applied = jdbc.queryForObject(
				"select count(*) from flyway_schema_history where success = true", Integer.class);
		assertThat(applied).isGreaterThanOrEqualTo(1);
	}
}
