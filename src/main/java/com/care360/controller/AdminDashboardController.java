package com.care360.controller;

import com.care360.dto.AdminDashboardResponse;
import com.care360.dto.AppointmentResponse;
import com.care360.dto.AppointmentTimeRequest;
import com.care360.dto.AvailabilityRequest;
import com.care360.dto.DepartmentRequest;
import com.care360.dto.DepartmentResponse;
import com.care360.dto.DoctorResponse;
import com.care360.service.DashboardService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@Profile({"mysql", "test"})
@PreAuthorize("hasRole('ADMIN')")
public class AdminDashboardController {

	private final DashboardService dashboardService;

	public AdminDashboardController(DashboardService dashboardService) {
		this.dashboardService = dashboardService;
	}

	@GetMapping("/dashboard")
	public AdminDashboardResponse dashboard() {
		return dashboardService.adminDashboard();
	}

	@GetMapping("/appointments")
	public java.util.List<AppointmentResponse> appointments() {
		return dashboardService.adminAppointments();
	}

	@PatchMapping("/appointments/{appointmentId}/cancel")
	public AppointmentResponse cancelAppointment(@PathVariable Long appointmentId) {
		return dashboardService.cancelAdminAppointment(appointmentId);
	}

	@PatchMapping("/appointments/{appointmentId}/reschedule")
	public AppointmentResponse rescheduleAppointment(
			@PathVariable Long appointmentId,
			@Valid @RequestBody AppointmentTimeRequest request) {
		return dashboardService.rescheduleAdminAppointment(appointmentId, request);
	}

	@PatchMapping("/doctors/{doctorId}/availability")
	public boolean updateDoctorAvailability(
			@PathVariable Long doctorId,
			@Valid @RequestBody AvailabilityRequest request) {
		return dashboardService.updateDoctorAvailability(doctorId, request);
	}

	@PostMapping("/departments")
	public ResponseEntity<DepartmentResponse> createDepartment(
			@Valid @RequestBody DepartmentRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(dashboardService.createDepartment(request));
	}

	@PatchMapping("/doctors/{doctorId}/departments/{departmentId}")
	public DoctorResponse assignDepartment(
			@PathVariable Long doctorId, @PathVariable Long departmentId) {
		return dashboardService.assignDepartment(doctorId, departmentId);
	}
}
