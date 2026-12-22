package com.care360.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public record AppointmentTimeRequest(
		@NotNull(message = "Choose a new appointment time.")
		@Future(message = "Appointment time must be in the future.")
		LocalDateTime scheduledAt) {
}
