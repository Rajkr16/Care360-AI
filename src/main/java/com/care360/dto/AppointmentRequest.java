package com.care360.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record AppointmentRequest(
		@NotNull(message = "Choose a doctor.")
		Long doctorId,

		@NotNull(message = "Choose an appointment date and time.")
		@Future(message = "Appointment time must be in the future.")
		LocalDateTime scheduledAt,

		@NotBlank(message = "Tell us briefly what the appointment is for.")
		@Size(max = 500, message = "Appointment reason must be 500 characters or fewer.")
		String reason) {
}
