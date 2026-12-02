package shift.scheduling.shift_scheduling.audit;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * 監査ログの保存と検索。追記のみとするため、削除のメソッドを持たない Repository を継承する。
 */
public interface AuditLogRepository extends Repository<AuditLog, Long> {

	AuditLog save(AuditLog log);

	@Query("""
			select a from AuditLog a
			where (:code is null or a.attemptedEmployeeCode = :code)
			  and (:action is null or a.action = :action)
			order by a.occurredAt desc, a.id desc
			""")
	Page<AuditLog> search(@Param("code") String code, @Param("action") AuditAction action, Pageable pageable);

	List<AuditLog> findByAttemptedEmployeeCodeOrderByIdAsc(String attemptedEmployeeCode);
}
