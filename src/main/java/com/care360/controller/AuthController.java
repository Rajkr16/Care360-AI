package com.care360.controller;

import com.care360.dto.MessageResponse;
import com.care360.dto.UserRegistrationRequest;
import com.care360.dto.UserResponse;
import com.care360.service.UserService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Profile({"mysql", "test"})
public class AuthController {

	private final UserService userService;

	public AuthController(UserService userService) {
		this.userService = userService;
	}

	@PostMapping("/register")
	public ResponseEntity<MessageResponse> registerPatient(
			@Valid @RequestBody UserRegistrationRequest request) {
		userService.registerPatient(request);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(new MessageResponse("Account created. You can now log in."));
	}

	@GetMapping("/me")
	public UserResponse currentUser(Authentication authentication) {
		return userService.findByEmail(authentication.getName());
	}
}
