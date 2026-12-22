package com.care360.controller;

import com.care360.dto.AppointmentRequest;
import com.care360.dto.AppointmentResponse;
import com.care360.dto.AppointmentTimeRequest;
import com.care360.dto.DoctorResponse;
import com.care360.dto.PatientDashboardResponse;
import com.care360.dto.ProfileUpdateRequest;
import com.care360.dto.QueueTrackingResponse;
import com.care360.dto.UserResponse;
import com.care360.service.DashboardService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/patient")
@Profile({"mysql", "test"})
public class PatientDashboardController {

	private final DashboardService dashboardService;

	public PatientDashboardController(DashboardService dashboardService) {
		this.dashboardService = dashboardService;
	}

	@GetMapping("/dashboard")
	public PatientDashboardResponse dashboard(Authentication authentication) {
		return dashboardService.patientDashboard(authentication.getName());
	}

	@GetMapping("/doctors")
	public List<DoctorResponse> doctors(
			@RequestParam(required = false) String name,
			@RequestParam(required = false) Long departmentId) {
		return dashboardService.findDoctors(name, departmentId);
	}

	@GetMapping("/appointments/track")
	public QueueTrackingResponse trackAppointment(
			Authentication authentication, @RequestParam(required = false) String token) {
		return dashboardService.trackAppointment(authentication.getName(), token);
	}

	@PostMapping("/appointments")
	public ResponseEntity<AppointmentResponse> bookAppointment(
			Authentication authentication,
			@Valid @RequestBody AppointmentRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(dashboardService.bookAppointment(authentication.getName(), request));
	}

	@PatchMapping("/appointments/{appointmentId}/cancel")
	public AppointmentResponse cancelAppointment(
			Authentication authentication, @PathVariable Long appointmentId) {
		return dashboardService.cancelAppointment(authentication.getName(), appointmentId);
	}

	@PatchMapping("/appointments/{appointmentId}/reschedule")
	public AppointmentResponse rescheduleAppointment(
			Authentication authentication,
			@PathVariable Long appointmentId,
			@Valid @RequestBody AppointmentTimeRequest request) {
		return dashboardService.rescheduleAppointment(authentication.getName(), appointmentId, request);
	}

	@PutMapping("/profile")
	public UserResponse updateProfile(
			Authentication authentication, @Valid @RequestBody ProfileUpdateRequest request) {
		return dashboardService.updateProfile(authentication.getName(), request);
	}
}
