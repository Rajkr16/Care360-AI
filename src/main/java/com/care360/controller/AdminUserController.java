package com.care360.controller;

import com.care360.dto.AccountStatusRequest;
import com.care360.dto.StaffUserRequest;
import com.care360.dto.UserResponse;
import com.care360.service.DashboardService;
import com.care360.service.UserService;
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

import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
@Profile({"mysql", "test"})
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

	private final UserService userService;
	private final DashboardService dashboardService;

	public AdminUserController(UserService userService, DashboardService dashboardService) {
		this.userService = userService;
		this.dashboardService = dashboardService;
	}

	@GetMapping
	public List<UserResponse> listUsers() {
		return userService.listUsers();
	}

	@PostMapping
	public ResponseEntity<UserResponse> createStaffUser(@Valid @RequestBody StaffUserRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(userService.createStaffAccount(request));
	}

	@PatchMapping("/{userId}/status")
	public UserResponse updateAccountStatus(
			@PathVariable Long userId, @Valid @RequestBody AccountStatusRequest request) {
		return dashboardService.updateAccountStatus(userId, request);
	}
}
