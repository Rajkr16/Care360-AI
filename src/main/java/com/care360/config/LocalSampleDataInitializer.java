package com.care360.config;

import com.care360.entity.CareUser;
import com.care360.entity.Department;
import com.care360.entity.UserRole;
import com.care360.repository.DepartmentRepository;
import com.care360.repository.UserRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@Profile("mysql & local")
public class LocalSampleDataInitializer implements ApplicationRunner {

	private final UserRepository userRepository;
	private final DepartmentRepository departmentRepository;
	private final PasswordEncoder passwordEncoder;

	public LocalSampleDataInitializer(
			UserRepository userRepository,
			DepartmentRepository departmentRepository,
			PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.departmentRepository = departmentRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		Department cardiology = department("Cardiology", "Fictional sample department for local testing.");
		Department familyMedicine = department(
				"Family Medicine", "Fictional sample department for local testing.");

		sampleDoctor(
				"sample.cardiology@care360.invalid",
				"Riley Hart",
				"+1 (555) 010-3620",
				cardiology);
		sampleDoctor(
				"sample.familymedicine@care360.invalid",
				"Jordan Reyes",
				"+1 (555) 010-3621",
				familyMedicine);
	}

	private Department department(String name, String description) {
		return departmentRepository.findByNameIgnoreCase(name)
				.orElseGet(() -> departmentRepository.save(new Department(name, description)));
	}

	private void sampleDoctor(String email, String name, String mobileNumber, Department department) {
		CareUser doctor = userRepository.findByEmailIgnoreCase(email).orElseGet(() ->
				userRepository.save(new CareUser(
						name,
						email,
						mobileNumber,
						passwordEncoder.encode(UUID.randomUUID().toString()),
						UserRole.DOCTOR)));
		if (doctor.getRole() != UserRole.DOCTOR) {
			throw new IllegalStateException("A local sample account email is already used by a non-doctor.");
		}
		if (doctor.getDepartment() == null) {
			doctor.setDepartment(department);
		}
	}
}
