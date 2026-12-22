package com.care360.repository;

import com.care360.entity.CareUser;
import com.care360.entity.UserRole;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<CareUser, Long> {

	Optional<CareUser> findByEmailIgnoreCase(String email);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select user from CareUser user where user.id = :id")
	Optional<CareUser> findByIdForUpdate(@Param("id") Long id);

	boolean existsByEmailIgnoreCase(String email);

	boolean existsByRole(UserRole role);

	List<CareUser> findAllByOrderByCreatedAtDesc();

	List<CareUser> findAllByRoleAndActiveTrueOrderByFullNameAsc(UserRole role);

	long countByRole(UserRole role);
}
