package com.care360.dto;

import com.care360.entity.AppointmentStatus;

import java.time.LocalDateTime;

public record QueueTrackingResponse(
		String token,
		String doctorName,
		String departmentName,
		LocalDateTime scheduledAt,
		AppointmentStatus status,
		Integer queuePosition,
		Integer patientsAhead,
		Integer estimatedWaitMinutes) {
}
