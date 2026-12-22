package com.care360.controller;

import com.care360.dto.AppointmentResponse;
import com.care360.dto.AvailabilityRequest;
import com.care360.dto.DoctorDashboardResponse;
import com.care360.service.DashboardService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/doctor")
@Profile({"mysql", "test"})
public class DoctorDashboardController {

	private final DashboardService dashboardService;

	public DoctorDashboardController(DashboardService dashboardService) {
		this.dashboardService = dashboardService;
	}

	@GetMapping("/dashboard")
	public DoctorDashboardResponse dashboard(Authentication authentication) {
		return dashboardService.doctorDashboard(authentication.getName());
	}

	@PostMapping("/queue/next")
	public AppointmentResponse callNextPatient(Authentication authentication) {
		return dashboardService.callNextPatient(authentication.getName());
	}

	@PostMapping("/appointments/{appointmentId}/complete")
	public AppointmentResponse completeConsultation(
			Authentication authentication, @PathVariable Long appointmentId) {
		return dashboardService.completeConsultation(authentication.getName(), appointmentId);
	}

	@PatchMapping("/availability")
	public boolean updateAvailability(
			Authentication authentication, @Valid @RequestBody AvailabilityRequest request) {
		return dashboardService.updateAvailability(authentication.getName(), request);
	}
}
