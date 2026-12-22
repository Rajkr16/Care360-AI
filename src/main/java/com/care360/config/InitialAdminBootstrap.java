package com.care360.config;

import com.care360.dto.StaffUserRequest;
import com.care360.entity.UserRole;
import com.care360.repository.UserRepository;
import com.care360.service.UserService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

@Component
@Profile("mysql & admin-bootstrap")
public class InitialAdminBootstrap implements ApplicationRunner {

	private static final Logger logger = LoggerFactory.getLogger(InitialAdminBootstrap.class);
	private static final String ADMIN_EMAIL = "admin@care360.com";

	private final UserRepository userRepository;
	private final UserService userService;
	private final Validator validator;
	private final String fullName;
	private final String mobileNumber;
	private final String password;

	public InitialAdminBootstrap(
			UserRepository userRepository,
			UserService userService,
			Validator validator,
			@Value("${ADMIN_NAME:Care360 Administrator}") String fullName,
			@Value("${ADMIN_MOBILE_NUMBER:+10000000000}") String mobileNumber,
			@Value("${ADMIN_PASSWORD:}") String password) {
		this.userRepository = userRepository;
		this.userService = userService;
		this.validator = validator;
		this.fullName = fullName;
		this.mobileNumber = mobileNumber;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (userRepository.existsByRole(UserRole.ADMIN)) {
			logger.info("Administrator bootstrap skipped because an ADMIN account already exists.");
			return;
		}
		if (password.isBlank()) {
			throw new IllegalStateException(
					"Set ADMIN_PASSWORD before using the mysql,admin-bootstrap profiles.");
		}

		StaffUserRequest request = new StaffUserRequest(
				fullName, ADMIN_EMAIL, mobileNumber, password, UserRole.ADMIN);
		Set<ConstraintViolation<StaffUserRequest>> violations = validator.validate(request);
		if (!violations.isEmpty()) {
			throw new IllegalStateException("Bootstrap administrator values do not meet account requirements.");
		}
		userService.createStaffAccount(request);
		logger.info("Initial ADMIN account created.");
	}
}
