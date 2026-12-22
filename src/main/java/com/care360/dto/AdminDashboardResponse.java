package com.care360.dto;

import java.util.List;

public record AdminDashboardResponse(
		long totalPatients,
		long totalDoctors,
		long totalAppointments,
		long waitingPatients,
		Double averageConsultationMinutes,
		Double averageWaitMinutes,
		List<DepartmentResponse> departments,
		List<AppointmentResponse> hospitalQueue) {
}
