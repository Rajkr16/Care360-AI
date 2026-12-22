package com.care360.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.care360.entity.CareUser;
import com.care360.entity.UserRole;
import com.care360.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthenticationIntegrationTests {

	private static final String PASSWORD = "Care360-Test-Password-1";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Test
	void registrationStoresBcryptPasswordAndAlwaysAssignsPatientRole() throws Exception {
		String email = uniqueEmail();

		mockMvc.perform(post("/api/auth/register")
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(registrationJson(email)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.message").value("Account created. You can now log in."))
				.andExpect(jsonPath("$.passwordHash").doesNotExist());

		CareUser storedUser = userRepository.findByEmailIgnoreCase(email).orElseThrow();
		assertEquals(UserRole.PATIENT, storedUser.getRole());
		assertNotEquals(PASSWORD, storedUser.getPasswordHash());
		assertTrue(passwordEncoder.matches(PASSWORD, storedUser.getPasswordHash()));
	}

	@Test
	void registrationRequiresCsrfAndRejectsDuplicateEmail() throws Exception {
		String email = uniqueEmail();
		String body = registrationJson(email);

		mockMvc.perform(post("/api/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/auth/register")
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isCreated());

		mockMvc.perform(post("/api/auth/register")
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body.replace(email, email.toUpperCase())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value(
						"An account with this email address already exists."));
	}

	@Test
	void loginCreatesSessionRoutesPatientAndLogoutEndsSession() throws Exception {
		String email = uniqueEmail();
		register(email);

		MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
						.with(csrf())
						.contentType(MediaType.APPLICATION_FORM_URLENCODED)
						.param("email", email)
						.param("password", PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.redirectUrl").value("/patient-dashboard.html"))
				.andExpect(jsonPath("$.role").value("PATIENT"))
				.andReturn();

		MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertNotNull(session);

		mockMvc.perform(get("/patient-dashboard.html").session(session))
				.andExpect(status().isOk());
		mockMvc.perform(get("/doctor-dashboard.html").session(session))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/auth/logout")
						.session(session)
						.with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.message").value("You have been logged out."));

		mockMvc.perform(get("/patient-dashboard.html"))
				.andExpect(redirectedUrl("/login.html"));
	}

	@Test
	void adminCanCreateStaffButPatientCannotManageAccounts() throws Exception {
		String staffEmail = uniqueEmail();
		String body = staffUserJson(staffEmail);

		mockMvc.perform(post("/api/admin/users")
						.with(user("patient@example.test").roles("PATIENT"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/admin/users")
						.with(user("admin@example.test").roles("ADMIN"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.role").value("DOCTOR"));

		assertEquals(
				UserRole.DOCTOR,
				userRepository.findByEmailIgnoreCase(staffEmail).orElseThrow().getRole());

		MvcResult doctorLogin = mockMvc.perform(post("/api/auth/login")
						.with(csrf())
						.contentType(MediaType.APPLICATION_FORM_URLENCODED)
						.param("email", staffEmail)
						.param("password", PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.redirectUrl").value("/doctor-dashboard.html"))
				.andReturn();
		MockHttpSession doctorSession = (MockHttpSession) doctorLogin.getRequest().getSession(false);
		assertNotNull(doctorSession);
		mockMvc.perform(get("/doctor-dashboard.html").session(doctorSession))
				.andExpect(status().isOk());

		String adminEmail = uniqueEmail();
		mockMvc.perform(post("/api/admin/users")
						.with(user("admin@example.test").roles("ADMIN"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(staffUserJson(adminEmail, "ADMIN")))
				.andExpect(status().isCreated());

		mockMvc.perform(post("/api/auth/login")
						.with(csrf())
						.contentType(MediaType.APPLICATION_FORM_URLENCODED)
						.param("email", adminEmail)
						.param("password", PASSWORD))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.redirectUrl").value("/admin-dashboard.html"))
				.andDo(result -> {
					MockHttpSession adminSession =
							(MockHttpSession) result.getRequest().getSession(false);
					assertNotNull(adminSession);
					mockMvc.perform(get("/admin").session(adminSession))
							.andExpect(redirectedUrl("/admin-dashboard.html"));
					mockMvc.perform(get("/admin/").session(adminSession))
							.andExpect(redirectedUrl("/admin-dashboard.html"));
					mockMvc.perform(get("/admin-dashboard.html").session(adminSession))
							.andExpect(status().isOk());
					mockMvc.perform(get("/admin-dashboard.html")
									.with(user("patient@example.test").roles("PATIENT")))
							.andExpect(status().isForbidden());
					mockMvc.perform(get("/admin/").with(user("patient@example.test").roles("PATIENT")))
							.andExpect(status().isForbidden());
					mockMvc.perform(post("/api/auth/logout")
									.session(adminSession)
									.with(csrf()))
							.andExpect(status().isOk());
					mockMvc.perform(get("/admin-dashboard.html"))
							.andExpect(redirectedUrl("/login.html"));
					mockMvc.perform(get("/admin/"))
							.andExpect(redirectedUrl("/login.html"));
				});
	}

	@Test
	void mismatchedPasswordsAreRejected() throws Exception {
		String email = uniqueEmail();
		String body = registrationJson(email, "different-password");

		mockMvc.perform(post("/api/auth/register")
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isBadRequest());

		assertTrue(userRepository.findByEmailIgnoreCase(email).isEmpty());
	}

	@Test
	void publicRegistrationCannotPromoteAnAccountToAdmin() throws Exception {
		String email = uniqueEmail();
		String body = registrationJson(email)
				.replace("\"mobileNumber\":", "\"role\":\"ADMIN\",\n  \"mobileNumber\":");

		mockMvc.perform(post("/api/auth/register")
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isCreated());

		assertEquals(
				UserRole.PATIENT,
				userRepository.findByEmailIgnoreCase(email).orElseThrow().getRole());
	}

	@Test
	void invalidCredentialsReceiveGenericUnauthorizedResponse() throws Exception {
		mockMvc.perform(post("/api/auth/login")
						.with(csrf())
						.contentType(MediaType.APPLICATION_FORM_URLENCODED)
						.param("email", uniqueEmail())
						.param("password", "incorrect-password"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value("Invalid email or password."));
	}

	@Test
	void databaseHealthEndpointRequiresAuthenticationOutsideLocalProfile() throws Exception {
		mockMvc.perform(get("/api/health/database"))
				.andExpect(status().isUnauthorized());
	}

	private void register(String email) throws Exception {
		mockMvc.perform(post("/api/auth/register")
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(registrationJson(email)))
				.andExpect(status().isCreated());
	}

	private String registrationJson(String email) {
		return registrationJson(email, PASSWORD);
	}

	private String registrationJson(String email, String confirmPassword) {
		return """
				{
				  "fullName": "Fictional Patient",
				  "email": "%s",
				  "mobileNumber": "+1 (555) 010-2040",
				  "password": "%s",
				  "confirmPassword": "%s"
				}
				""".formatted(email, PASSWORD, confirmPassword);
	}

	private String staffUserJson(String email) {
		return staffUserJson(email, "DOCTOR");
	}

	private String staffUserJson(String email, String role) {
		return """
				{
				  "fullName": "Fictional Doctor",
				  "email": "%s",
				  "mobileNumber": "+1 (555) 010-2041",
				  "password": "%s",
				  "role": "%s"
				}
				""".formatted(email, PASSWORD, role);
	}

	private String uniqueEmail() {
		return "care360-" + UUID.randomUUID() + "@example.test";
	}
}
