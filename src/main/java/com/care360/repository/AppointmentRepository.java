package com.care360.repository;

import com.care360.entity.Appointment;
import com.care360.entity.AppointmentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select appointment from Appointment appointment where appointment.id = :id")
	Optional<Appointment> findByIdForUpdate(@Param("id") Long id);

	List<Appointment> findByPatientIdOrderByScheduledAtDesc(Long patientId);

	Optional<Appointment> findByTokenAndPatientId(String token, Long patientId);

	List<Appointment> findAllByOrderByScheduledAtDesc();

	List<Appointment> findByDoctorIdAndScheduledAtBetweenOrderByScheduledAtAsc(
			Long doctorId, LocalDateTime start, LocalDateTime end);

	List<Appointment> findByStatusInAndScheduledAtBetweenOrderByScheduledAtAsc(
			Collection<AppointmentStatus> statuses, LocalDateTime start, LocalDateTime end);

	List<Appointment> findByDoctorIdAndStatusAndCompletedAtAfter(
			Long doctorId, AppointmentStatus status, LocalDateTime completedAfter);

	List<Appointment> findByDoctorIdAndStatusOrderByCompletedAtDesc(
			Long doctorId, AppointmentStatus status);

	long countByStatusInAndScheduledAtBetween(
			Collection<AppointmentStatus> statuses, LocalDateTime start, LocalDateTime end);

	long countByStatus(AppointmentStatus status);

	boolean existsByDoctorIdAndScheduledAtAndStatusIn(
			Long doctorId, LocalDateTime scheduledAt, Collection<AppointmentStatus> statuses);

	boolean existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
			Long doctorId, LocalDateTime scheduledAt, Collection<AppointmentStatus> statuses, Long appointmentId);
}
