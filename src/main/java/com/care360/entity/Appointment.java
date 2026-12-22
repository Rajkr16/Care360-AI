package com.care360.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "appointments")
public class Appointment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(optional = false)
	@JoinColumn(name = "patient_id", nullable = false)
	private CareUser patient;

	@ManyToOne(optional = false)
	@JoinColumn(name = "doctor_id", nullable = false)
	private CareUser doctor;

	@Column(name = "scheduled_at", nullable = false)
	private LocalDateTime scheduledAt;

	@Column(nullable = false, length = 32, unique = true)
	private String token;

	@Column(nullable = false, length = 500)
	private String reason;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private AppointmentStatus status = AppointmentStatus.BOOKED;

	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	@Column(name = "started_at")
	private LocalDateTime startedAt;

	@Column(name = "completed_at")
	private LocalDateTime completedAt;

	protected Appointment() {
	}

	public Appointment(CareUser patient, CareUser doctor, LocalDateTime scheduledAt, String reason) {
		this.patient = patient;
		this.doctor = doctor;
		this.scheduledAt = scheduledAt;
		this.reason = reason;
	}

	@PrePersist
	void initialize() {
		createdAt = LocalDateTime.now();
	}

	public void assignToken() {
		token = "C360-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
	}

	public void reschedule(LocalDateTime scheduledAt) {
		this.scheduledAt = scheduledAt;
	}

	public void start() {
		status = AppointmentStatus.IN_PROGRESS;
		startedAt = LocalDateTime.now();
	}

	public void complete() {
		status = AppointmentStatus.COMPLETED;
		completedAt = LocalDateTime.now();
	}

	public void cancel() {
		status = AppointmentStatus.CANCELLED;
	}

	public Long getId() {
		return id;
	}

	public CareUser getPatient() {
		return patient;
	}

	public CareUser getDoctor() {
		return doctor;
	}

	public LocalDateTime getScheduledAt() {
		return scheduledAt;
	}

	public String getToken() {
		return token;
	}

	public String getReason() {
		return reason;
	}

	public AppointmentStatus getStatus() {
		return status;
	}

	public LocalDateTime getStartedAt() {
		return startedAt;
	}

	public LocalDateTime getCompletedAt() {
		return completedAt;
	}
}
