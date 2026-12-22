package com.care360.security;

import com.care360.entity.Appointment;
import com.care360.entity.AppointmentStatus;
import com.care360.entity.CareUser;
import com.care360.entity.Department;
import com.care360.entity.UserRole;
import com.care360.repository.AppointmentRepository;
import com.care360.repository.DepartmentRepository;
import com.care360.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.nullValue;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DashboardIntegrationTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private DepartmentRepository departmentRepository;

	@Autowired
	private AppointmentRepository appointmentRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	private String patientEmail;
	private String doctorEmail;
	private String adminEmail;
	private Long doctorId;
	private Long patientId;

	@Test
	void patientCanLoadAndFilterDoctorsByDepartment() throws Exception {
		Department cardiology = departmentRepository.saveAndFlush(
				new Department("Cardiology", "Heart care"));
		CareUser doctor = userRepository.findById(doctorId).orElseThrow();
		doctor.setDepartment(cardiology);
		doctor.setAvailable(false);
		userRepository.saveAndFlush(doctor);
		CareUser disabledDoctor = saveUser(
				"Disabled Doctor", uniqueEmail("disabled-doctor"), UserRole.DOCTOR);
		disabledDoctor.setActive(false);
		userRepository.saveAndFlush(disabledDoctor);

		mockMvc.perform(get("/api/directory/doctors"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].fullName").value("Test Doctor"))
				.andExpect(jsonPath("$[0].department").value("Cardiology"))
				.andExpect(jsonPath("$[0].available").value(false))
				.andExpect(jsonPath("$[0].email").doesNotExist())
				.andExpect(jsonPath("$[0].mobileNumber").doesNotExist())
				.andExpect(jsonPath("$[0].passwordHash").doesNotExist())
				.andExpect(jsonPath("$[0].patientId").doesNotExist());

		mockMvc.perform(get("/api/directory/doctors")
						.param("name", "test doc")
						.param("departmentId", cardiology.getId().toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));

		mockMvc.perform(get("/api/directory/departments"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(cardiology.getId()))
				.andExpect(jsonPath("$[0].name").value("Cardiology"))
				.andExpect(jsonPath("$[0].description").doesNotExist());

		mockMvc.perform(get("/api/patient/doctors")
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].fullName").value("Test Doctor"))
				.andExpect(jsonPath("$[0].department").value("Cardiology"));

		mockMvc.perform(get("/api/patient/doctors")
						.param("departmentId", cardiology.getId().toString())
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].id").value(doctorId));

		mockMvc.perform(get("/api/patient/dashboard")
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.departments.length()").value(1))
				.andExpect(jsonPath("$.doctors.length()").value(1));
	}

	@Test
	void concurrentBookingsCannotReserveTheSameDoctorTime() {
		String scheduledAt = LocalDateTime.now().plusMinutes(30).withSecond(0).withNano(0)
				.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
		String request = """
				{"doctorId":%d,"scheduledAt":"%s","reason":"Concurrent booking check"}
				""".formatted(doctorId, scheduledAt);

		CompletableFuture<Integer> first = CompletableFuture.supplyAsync(
				() -> bookingStatus(request));
		CompletableFuture<Integer> second = CompletableFuture.supplyAsync(
				() -> bookingStatus(request));

		org.assertj.core.api.Assertions.assertThat(List.of(first.join(), second.join()))
				.containsExactlyInAnyOrder(201, 400);
	}

	@BeforeEach
	void setUp() {
		patientEmail = uniqueEmail("patient");
		doctorEmail = uniqueEmail("doctor");
		adminEmail = uniqueEmail("admin");
		CareUser patient = saveUser("Test Patient", patientEmail, UserRole.PATIENT);
		CareUser doctor = saveUser("Test Doctor", doctorEmail, UserRole.DOCTOR);
		saveUser("Test Admin", adminEmail, UserRole.ADMIN);
		patientId = patient.getId();
		doctorId = doctor.getId();
	}

	@AfterEach
	void cleanUp() {
		appointmentRepository.deleteAll();
		userRepository.deleteAll();
		departmentRepository.deleteAll();
	}

	@Test
	void patientBooksAndOwnsAppointmentWhileDoctorRunsConsultation() throws Exception {
		LocalDateTime scheduledTime = LocalDateTime.now().plusMinutes(20).withSecond(0).withNano(0);
		String scheduledAt = scheduledTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
		String request = """
				{"doctorId":%d,"scheduledAt":"%s","reason":"Annual check-up"}
				""".formatted(doctorId, scheduledAt);

		String appointmentResponse = mockMvc.perform(post("/api/patient/appointments")
						.with(user(patientEmail).roles("PATIENT"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.patientId").value(patientId))
				.andExpect(jsonPath("$.status").value("BOOKED"))
				.andReturn()
				.getResponse()
				.getContentAsString();
		org.assertj.core.api.Assertions.assertThat(appointmentResponse).contains("C360-");
		long appointmentId = appointmentRepository.findByPatientIdOrderByScheduledAtDesc(patientId)
				.getFirst().getId();
		String bookedToken = appointmentRepository.findById(appointmentId).orElseThrow().getToken();
		mockMvc.perform(get("/api/patient/appointments/track")
						.param("token", bookedToken)
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.token").value(bookedToken))
				.andExpect(jsonPath("$.doctorName").value("Test Doctor"))
				.andExpect(jsonPath("$.status").value("BOOKED"))
				.andExpect(jsonPath("$.queuePosition").value(1))
				.andExpect(jsonPath("$.patientsAhead").value(0));

		mockMvc.perform(get("/api/patient/dashboard")
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.upcomingAppointments.length()").value(1))
				.andExpect(jsonPath("$.upcomingAppointments[0].reason").value("Annual check-up"));

		String otherPatient = uniqueEmail("other");
		saveUser("Other Patient", otherPatient, UserRole.PATIENT);
		mockMvc.perform(get("/api/patient/dashboard")
						.with(user(otherPatient).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.upcomingAppointments.length()").value(0));

		if (scheduledTime.toLocalDate().equals(LocalDate.now())) {
			mockMvc.perform(get("/api/doctor/dashboard")
							.with(user(doctorEmail).roles("DOCTOR")))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.waitingPatients").value(1));

			mockMvc.perform(post("/api/doctor/queue/next")
							.with(user(doctorEmail).roles("DOCTOR"))
							.with(csrf()))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.status").value("IN_PROGRESS"));
		} else {
			mockMvc.perform(get("/api/doctor/dashboard")
							.with(user(doctorEmail).roles("DOCTOR")))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.waitingPatients").value(0));
			Appointment appointment = appointmentRepository.findById(appointmentId).orElseThrow();
			appointment.start();
			appointmentRepository.saveAndFlush(appointment);
		}

		String otherDoctor = uniqueEmail("other-doctor");
		saveUser("Other Doctor", otherDoctor, UserRole.DOCTOR);
		mockMvc.perform(post("/api/doctor/appointments/{appointmentId}/complete", appointmentId)
						.with(user(otherDoctor).roles("DOCTOR"))
						.with(csrf()))
				.andExpect(status().isBadRequest());

		mockMvc.perform(post("/api/doctor/appointments/{appointmentId}/complete", appointmentId)
						.with(user(doctorEmail).roles("DOCTOR"))
						.with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("COMPLETED"));

		mockMvc.perform(get("/api/patient/dashboard")
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.appointmentHistory[0].status").value("COMPLETED"));
	}

	@Test
	void patientCanTrackOnlyOwnedTokenAndQueueReflectsAppointmentStatus() throws Exception {
		Department cardiology = departmentRepository.saveAndFlush(
				new Department("Cardiology", "Heart care"));
		CareUser doctor = userRepository.findById(doctorId).orElseThrow();
		doctor.setDepartment(cardiology);
		userRepository.saveAndFlush(doctor);

		LocalDateTime visitDate = LocalDateTime.now().withHour(10).withMinute(0).withSecond(0).withNano(0);
		Appointment earlier = saveAppointment(visitDate, "Earlier appointment");
		Appointment tracked = saveAppointment(visitDate.plusMinutes(20), "Private patient reason");
		saveAppointment(visitDate.plusDays(1), "Next-day appointment");
		CareUser otherDoctor = saveUser("Other Doctor", uniqueEmail("other-doctor"), UserRole.DOCTOR);
		Appointment differentDoctorAppointment = new Appointment(
				userRepository.findById(patientId).orElseThrow(),
				otherDoctor,
				visitDate.minusMinutes(10),
				"Different doctor appointment");
		differentDoctorAppointment.assignToken();
		appointmentRepository.saveAndFlush(differentDoctorAppointment);
		Appointment historical = saveAppointment(visitDate.minusDays(1), "Completed consultation");
		historical.start();
		historical.complete();
		ReflectionTestUtils.setField(historical, "startedAt", LocalDateTime.now().minusMinutes(25));
		ReflectionTestUtils.setField(historical, "completedAt", LocalDateTime.now().minusMinutes(5));
		appointmentRepository.saveAndFlush(historical);

		mockMvc.perform(get("/api/patient/appointments/track")
						.param("token", tracked.getToken().toLowerCase())
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.token").value(tracked.getToken()))
				.andExpect(jsonPath("$.doctorName").value("Test Doctor"))
				.andExpect(jsonPath("$.departmentName").value("Cardiology"))
				.andExpect(jsonPath("$.status").value("BOOKED"))
				.andExpect(jsonPath("$.queuePosition").value(2))
				.andExpect(jsonPath("$.patientsAhead").value(1))
				.andExpect(jsonPath("$.estimatedWaitMinutes").value(20))
				.andExpect(jsonPath("$.patientId").doesNotExist())
				.andExpect(jsonPath("$.patientName").doesNotExist())
				.andExpect(jsonPath("$.reason").doesNotExist());

		String otherPatientEmail = uniqueEmail("other-patient");
		saveUser("Other Patient", otherPatientEmail, UserRole.PATIENT);
		mockMvc.perform(get("/api/patient/appointments/track")
						.param("token", tracked.getToken())
						.with(user(otherPatientEmail).roles("PATIENT")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value(
						"We couldn't find an appointment with that token on your account. "
								+ "Check the token or sign in to the account that booked it."));

		mockMvc.perform(get("/api/patient/appointments/track")
						.param("token", tracked.getToken()))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/patient/appointments/track")
						.param("token", "C360-NOT-VALID")
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value(
						"We couldn't find an appointment with that token on your account. "
								+ "Check the token or sign in to the account that booked it."));

		earlier.start();
		ReflectionTestUtils.setField(earlier, "startedAt", LocalDateTime.now().minusMinutes(25));
		appointmentRepository.saveAndFlush(earlier);
		mockMvc.perform(get("/api/patient/appointments/track")
						.param("token", tracked.getToken())
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.estimatedWaitMinutes").value(0));

		earlier.complete();
		appointmentRepository.saveAndFlush(earlier);
		mockMvc.perform(get("/api/patient/appointments/track")
						.param("token", tracked.getToken())
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.queuePosition").value(1))
				.andExpect(jsonPath("$.patientsAhead").value(0));

		tracked.start();
		appointmentRepository.saveAndFlush(tracked);
		mockMvc.perform(get("/api/patient/appointments/track")
						.param("token", tracked.getToken())
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("IN_PROGRESS"))
				.andExpect(jsonPath("$.queuePosition").value(1));

		tracked.complete();
		appointmentRepository.saveAndFlush(tracked);
		mockMvc.perform(get("/api/patient/appointments/track")
						.param("token", tracked.getToken())
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("COMPLETED"))
				.andExpect(jsonPath("$.queuePosition").value(nullValue()))
				.andExpect(jsonPath("$.patientsAhead").value(nullValue()));

		Appointment cancelled = saveAppointment(visitDate.plusMinutes(40), "Cancelled appointment");
		cancelled.cancel();
		appointmentRepository.saveAndFlush(cancelled);
		mockMvc.perform(get("/api/patient/appointments/track")
						.param("token", cancelled.getToken())
						.with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"))
				.andExpect(jsonPath("$.queuePosition").value(nullValue()));
	}

	@Test
	void adminCanManageDepartmentsAccountsAndReadDatabaseBackedStatistics() throws Exception {
		mockMvc.perform(post("/api/admin/departments")
						.with(user(adminEmail).roles("ADMIN"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Cardiology\",\"description\":\"Heart care\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("Cardiology"))
				.andReturn();
		long departmentId = departmentRepository.findAllByOrderByNameAsc().getFirst().getId();

		mockMvc.perform(patch("/api/admin/doctors/{doctorId}/departments/{departmentId}", doctorId, departmentId)
						.with(user(adminEmail).roles("ADMIN"))
						.with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.department").value("Cardiology"));

		mockMvc.perform(patch("/api/admin/doctors/{doctorId}/availability", doctorId)
						.with(user(adminEmail).roles("ADMIN"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"available\":false}"))
				.andExpect(status().isOk())
				.andExpect(content().string("false"));

		Appointment appointment = new Appointment(
				userRepository.findById(patientId).orElseThrow(),
				userRepository.findById(doctorId).orElseThrow(),
				LocalDateTime.now().plusDays(1),
				"Admin appointment management test");
		appointment.assignToken();
		Long appointmentId = appointmentRepository.saveAndFlush(appointment).getId();

		mockMvc.perform(get("/api/admin/dashboard")
						.with(user(adminEmail).roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalPatients").value(1))
				.andExpect(jsonPath("$.totalDoctors").value(1))
				.andExpect(jsonPath("$.totalAppointments").value(1))
				.andExpect(jsonPath("$.averageWaitMinutes").value(nullValue()));

		mockMvc.perform(get("/api/admin/appointments")
						.with(user(adminEmail).roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].patientName").value("Test Patient"))
				.andExpect(jsonPath("$[0].reason").value("Admin appointment management test"));

		String newScheduledAt = LocalDateTime.now().plusDays(2).withSecond(0).withNano(0)
				.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
		mockMvc.perform(patch("/api/admin/appointments/{appointmentId}/reschedule", appointmentId)
						.with(user(adminEmail).roles("ADMIN"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"scheduledAt\":\"" + newScheduledAt + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.scheduledAt").value(newScheduledAt));

		mockMvc.perform(patch("/api/admin/appointments/{appointmentId}/cancel", appointmentId)
						.with(user(adminEmail).roles("ADMIN"))
						.with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		mockMvc.perform(patch("/api/admin/users/{userId}/status", patientId)
						.with(user(adminEmail).roles("ADMIN"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"active\":false}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(false));

		mockMvc.perform(get("/patient-dashboard.html").with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isOk());
		mockMvc.perform(get("/doctor-dashboard.html").with(user(doctorEmail).roles("DOCTOR")))
				.andExpect(status().isOk());
		mockMvc.perform(get("/admin-dashboard.html").with(user(adminEmail).roles("ADMIN")))
				.andExpect(status().isOk());
		mockMvc.perform(get("/admin-dashboard.html").with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/admin/dashboard").with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/admin/appointments").with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/patient/dashboard").with(user(patientEmail).roles("PATIENT")))
				.andExpect(status().isForbidden());
	}

	private CareUser saveUser(String name, String email, UserRole role) {
		return userRepository.saveAndFlush(new CareUser(
				name,
				email,
				"+1 (555) 010-2040",
				passwordEncoder.encode("Dashboard-Test-Password-1"),
				role));
	}

	private Appointment saveAppointment(LocalDateTime scheduledAt, String reason) {
		Appointment appointment = new Appointment(
				userRepository.findById(patientId).orElseThrow(),
				userRepository.findById(doctorId).orElseThrow(),
				scheduledAt,
				reason);
		appointment.assignToken();
		return appointmentRepository.saveAndFlush(appointment);
	}

	private String uniqueEmail(String type) {
		return type + "-" + UUID.randomUUID() + "@example.test";
	}

	private int bookingStatus(String request) {
		try {
			return mockMvc.perform(post("/api/patient/appointments")
							.with(user(patientEmail).roles("PATIENT"))
							.with(csrf())
							.contentType(MediaType.APPLICATION_JSON)
							.content(request))
					.andReturn()
					.getResponse()
					.getStatus();
		} catch (Exception exception) {
			throw new CompletionException(exception);
		}
	}
}
