package com.care360.controller;

import com.care360.dto.DepartmentOptionResponse;
import com.care360.dto.DoctorResponse;
import com.care360.service.DashboardService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/directory")
@Profile({"mysql", "test"})
public class DirectoryController {

	private final DashboardService dashboardService;

	public DirectoryController(DashboardService dashboardService) {
		this.dashboardService = dashboardService;
	}

	@GetMapping("/doctors")
	public List<DoctorResponse> doctors(
			@RequestParam(required = false) String name,
			@RequestParam(required = false) Long departmentId) {
		return dashboardService.findDoctors(name, departmentId);
	}

	@GetMapping("/departments")
	public List<DepartmentOptionResponse> departments() {
		return dashboardService.findDepartments();
	}
}
