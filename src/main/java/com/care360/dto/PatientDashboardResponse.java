package com.care360.dto;

import java.util.List;

public record PatientDashboardResponse(
		UserResponse profile,
		List<DepartmentResponse> departments,
		List<DoctorResponse> doctors,
		List<AppointmentResponse> upcomingAppointments,
		List<AppointmentResponse> appointmentHistory,
		boolean notificationsPending) {
}
