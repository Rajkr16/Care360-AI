package com.care360.config;

import com.care360.entity.CareUser;
import com.care360.entity.UserRole;
import com.care360.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:care360_admin_bootstrap_test;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"ADMIN_PASSWORD=Bootstrap-Only-Test-Password-1"
})
@ActiveProfiles({"test", "mysql", "admin-bootstrap"})
@AutoConfigureMockMvc
class InitialAdminBootstrapTests {

	private static final String ADMIN_PASSWORD = "Bootstrap-Only-Test-Password-1";

	@Autowired
	private InitialAdminBootstrap bootstrap;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private MockMvc mockMvc;

	@Test
	void createsOneBcryptAdminAndSkipsExistingAccountsOnSubsequentRuns() throws Exception {
		CareUser admin = userRepository.findByEmailIgnoreCase("admin@care360.com")
				.orElseThrow();
		assertEquals(UserRole.ADMIN, admin.getRole());
		assertTrue(admin.isActive());
		assertTrue(passwordEncoder.matches(ADMIN_PASSWORD, admin.getPasswordHash()));
		assertEquals(1, userRepository.countByRole(UserRole.ADMIN));

		userRepository.save(new CareUser(
				"Existing Patient",
				"existing-patient@example.test",
				"+15550102040",
				passwordEncoder.encode("Existing-Test-Password-1"),
				UserRole.PATIENT));
		userRepository.save(new CareUser(
				"Existing Doctor",
				"existing-doctor@example.test",
				"+15550102041",
				passwordEncoder.encode("Existing-Test-Password-2"),
				UserRole.DOCTOR));
		bootstrap.run(new DefaultApplicationArguments());

		assertEquals(1, userRepository.countByRole(UserRole.ADMIN));
		assertTrue(userRepository.findByEmailIgnoreCase("admin@care360.com").isPresent());
		assertTrue(userRepository.findByEmailIgnoreCase("existing-patient@example.test").isPresent());
		assertTrue(userRepository.findByEmailIgnoreCase("existing-doctor@example.test").isPresent());

		var login = mockMvc.perform(post("/api/auth/login")
						.with(csrf())
						.contentType(MediaType.APPLICATION_FORM_URLENCODED)
						.param("email", "admin@care360.com")
						.param("password", ADMIN_PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.role").value("ADMIN"))
				.andExpect(jsonPath("$.redirectUrl").value("/admin-dashboard.html"))
				.andReturn();
		MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
		assertTrue(session != null);
		mockMvc.perform(get("/admin-dashboard.html").session(session))
				.andExpect(status().isOk());
	}
}
