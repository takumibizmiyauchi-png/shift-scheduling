package shift.scheduling.shift_scheduling.employee;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 従業員(employees)。物理削除はせず、enabled で無効化する。
 */
@Entity
@Table(name = "employees")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Employee {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 社員ID(ログインID)。 */
	@Column(nullable = false, unique = true, length = 20)
	private String employeeCode;

	@Column(nullable = false, length = 50)
	private String name;

	/** BCrypt でハッシュ化したパスワード。 */
	@Column(nullable = false, length = 100)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private Role role;

	@Column(nullable = false)
	private boolean enabled;

	@Column(nullable = false)
	private LocalDate hireDate;

	private LocalDate retireDate;

	@Column(nullable = false)
	private int displayOrder;

	/** 連続ログイン失敗回数。 */
	@Column(nullable = false)
	private int failedLoginCount;

	/** ロック期限。この時刻より前はログインできない。ロックしていなければ null。 */
	private LocalDateTime lockedUntil;

	@Column(nullable = false)
	private LocalDateTime createdAt;

	@Column(nullable = false)
	private LocalDateTime updatedAt;

	public Employee(String employeeCode, String name, String passwordHash, Role role,
			LocalDate hireDate, int displayOrder, LocalDateTime now) {
		this.employeeCode = employeeCode;
		this.name = name;
		this.passwordHash = passwordHash;
		this.role = role;
		this.enabled = true;
		this.hireDate = hireDate;
		this.displayOrder = displayOrder;
		this.createdAt = now;
		this.updatedAt = now;
	}

	/** 指定した時刻にロック中かどうか。ロック期限を過ぎていればロック中ではない。 */
	public boolean isLockedAt(LocalDateTime now) {
		return lockedUntil != null && now.isBefore(lockedUntil);
	}

	/**
	 * パスワード誤りを記録する。失敗回数が上限に達したらロックする。
	 * ロック期限が切れた後の失敗は、回数を数え直す。
	 *
	 * @return この失敗でロックした場合は true
	 */
	public boolean recordLoginFailure(int maxAttempts, Duration lockDuration, LocalDateTime now) {
		if (lockedUntil != null && !now.isBefore(lockedUntil)) {
			failedLoginCount = 0;
			lockedUntil = null;
		}
		failedLoginCount++;
		updatedAt = now;
		if (lockedUntil == null && failedLoginCount >= maxAttempts) {
			lockedUntil = now.plus(lockDuration);
			return true;
		}
		return false;
	}

	/** ログイン成功時に、失敗回数とロックを解除する。 */
	public void recordLoginSuccess(LocalDateTime now) {
		resetLock(now);
	}

	/** 管理者によるロック解除。 */
	public void unlock(LocalDateTime now) {
		resetLock(now);
	}

	/** 基本情報を更新する。 */
	public void updateProfile(String name, Role role, LocalDate hireDate, LocalDate retireDate,
			int displayOrder, LocalDateTime now) {
		this.name = name;
		this.role = role;
		this.hireDate = hireDate;
		this.retireDate = retireDate;
		this.displayOrder = displayOrder;
		this.updatedAt = now;
	}

	/** パスワードを再設定する(ハッシュ済みの値)。ロックと失敗回数もクリアする。 */
	public void changePasswordHash(String passwordHash, LocalDateTime now) {
		this.passwordHash = passwordHash;
		resetLock(now);
	}

	/** 有効に戻す。 */
	public void enable(LocalDateTime now) {
		this.enabled = true;
		this.updatedAt = now;
	}

	/** 指定した日が在籍期間内か(入社日以降、退職日以前)。 */
	public boolean isEmployedOn(LocalDate date) {
		return !date.isBefore(hireDate) && (retireDate == null || !date.isAfter(retireDate));
	}

	/** 無効化する(ログイン不可)。 */
	public void disable(LocalDateTime now) {
		this.enabled = false;
		this.updatedAt = now;
	}

	private void resetLock(LocalDateTime now) {
		this.failedLoginCount = 0;
		this.lockedUntil = null;
		this.updatedAt = now;
	}
}
