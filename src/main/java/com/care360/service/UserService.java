package com.care360.service;

import com.care360.dto.StaffUserRequest;
import com.care360.dto.UserRegistrationRequest;
import com.care360.dto.UserResponse;
import com.care360.entity.CareUser;
import com.care360.entity.UserRole;
import com.care360.exception.DuplicateEmailException;
import com.care360.exception.InactiveAccountException;
import com.care360.repository.UserRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@Profile({"mysql", "test"})
@Transactional
public class UserService {

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	public UserResponse registerPatient(UserRegistrationRequest request) {
		return createUser(
				request.fullName(),
				request.email(),
				request.mobileNumber(),
				request.password(),
				UserRole.PATIENT);
	}

	public UserResponse createStaffAccount(StaffUserRequest request) {
		if (request.role() == UserRole.PATIENT) {
			throw new IllegalArgumentException("Administrative provisioning only supports staff roles.");
		}
		return createUser(
				request.fullName(),
				request.email(),
				request.mobileNumber(),
				request.password(),
				request.role());
	}

	@Transactional(readOnly = true)
	public UserResponse findByEmail(String email) {
		return userRepository.findByEmailIgnoreCase(normalizeEmail(email))
				.map(user -> {
					if (!user.isActive()) {
						throw new InactiveAccountException();
					}
					return UserResponse.from(user);
				})
				.orElseThrow(() -> new IllegalArgumentException("User account was not found."));
	}

	@Transactional(readOnly = true)
	public List<UserResponse> listUsers() {
		return userRepository.findAllByOrderByCreatedAtDesc().stream()
				.map(UserResponse::from)
				.toList();
	}

	private UserResponse createUser(
			String fullName,
			String email,
			String mobileNumber,
			String rawPassword,
			UserRole role) {
		String normalizedEmail = normalizeEmail(email);
		if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
			throw new DuplicateEmailException();
		}

		CareUser user = new CareUser(
				fullName.trim(),
				normalizedEmail,
				mobileNumber.trim(),
				passwordEncoder.encode(rawPassword),
				role);
		return UserResponse.from(userRepository.save(user));
	}

	private String normalizeEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}
}
