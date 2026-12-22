package com.care360.dto;

import com.care360.entity.Appointment;
import com.care360.entity.AppointmentStatus;

import java.time.LocalDateTime;

public record AppointmentResponse(
		Long id,
		Long doctorId,
		String doctorName,
		Long patientId,
		String patientName,
		LocalDateTime scheduledAt,
		String token,
		String reason,
		AppointmentStatus status,
		Integer queuePosition,
		Integer estimatedWaitMinutes) {

	public static AppointmentResponse from(
			Appointment appointment, Integer queuePosition, Integer estimatedWaitMinutes) {
		return new AppointmentResponse(
				appointment.getId(),
				appointment.getDoctor().getId(),
				appointment.getDoctor().getFullName(),
				appointment.getPatient().getId(),
				appointment.getPatient().getFullName(),
				appointment.getScheduledAt(),
				appointment.getToken(),
				appointment.getReason(),
				appointment.getStatus(),
				queuePosition,
				estimatedWaitMinutes);
	}
}
