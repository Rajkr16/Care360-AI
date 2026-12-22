package com.care360.dto;

import java.util.List;

public record DoctorDashboardResponse(
		List<AppointmentResponse> todayAppointments,
		long waitingPatients,
		long completedToday,
		boolean available,
		Double averageConsultationMinutes,
		List<AppointmentResponse> appointmentHistory) {
}
