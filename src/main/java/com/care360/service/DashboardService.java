package com.care360.service;

import com.care360.dto.AccountStatusRequest;
import com.care360.dto.AdminDashboardResponse;
import com.care360.dto.AppointmentRequest;
import com.care360.dto.AppointmentResponse;
import com.care360.dto.AppointmentTimeRequest;
import com.care360.dto.AvailabilityRequest;
import com.care360.dto.DepartmentOptionResponse;
import com.care360.dto.DepartmentRequest;
import com.care360.dto.DepartmentResponse;
import com.care360.dto.DoctorDashboardResponse;
import com.care360.dto.DoctorResponse;
import com.care360.dto.PatientDashboardResponse;
import com.care360.dto.ProfileUpdateRequest;
import com.care360.dto.QueueTrackingResponse;
import com.care360.dto.UserResponse;
import com.care360.entity.Appointment;
import com.care360.entity.AppointmentStatus;
import com.care360.entity.CareUser;
import com.care360.entity.Department;
import com.care360.entity.UserRole;
import com.care360.exception.InactiveAccountException;
import com.care360.repository.AppointmentRepository;
import com.care360.repository.DepartmentRepository;
import com.care360.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.annotation.Profile;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@Profile({"mysql", "test"})
@Transactional
public class DashboardService {

	private static final Set<AppointmentStatus> ACTIVE_STATUSES =
			EnumSet.of(AppointmentStatus.BOOKED, AppointmentStatus.IN_PROGRESS);

	private final UserRepository userRepository;
	private final DepartmentRepository departmentRepository;
	private final AppointmentRepository appointmentRepository;

	public DashboardService(
			UserRepository userRepository,
			DepartmentRepository departmentRepository,
			AppointmentRepository appointmentRepository) {
		this.userRepository = userRepository;
		this.departmentRepository = departmentRepository;
		this.appointmentRepository = appointmentRepository;
	}

	@Transactional(readOnly = true)
	public PatientDashboardResponse patientDashboard(String email) {
		CareUser patient = requireUser(email);
		List<Appointment> visits = appointmentRepository.findByPatientIdOrderByScheduledAtDesc(patient.getId());
		List<Appointment> upcoming = visits.stream()
				.filter(visit -> ACTIVE_STATUSES.contains(visit.getStatus()))
				.toList();
		List<Appointment> history = visits.stream()
				.filter(visit -> visit.getStatus() == AppointmentStatus.COMPLETED
						|| visit.getStatus() == AppointmentStatus.CANCELLED)
				.toList();

		return new PatientDashboardResponse(
				UserResponse.from(patient),
				departmentRepository.findAllByOrderByNameAsc().stream().map(DepartmentResponse::from).toList(),
				userRepository.findAllByRoleAndActiveTrueOrderByFullNameAsc(UserRole.DOCTOR).stream()
						.map(DoctorResponse::from).toList(),
				upcoming.stream().map(this::patientAppointmentResponse).toList(),
				history.stream().map(visit -> AppointmentResponse.from(visit, null, null)).toList(),
				true);
	}

	@Transactional(readOnly = true)
	public List<DoctorResponse> findDoctors(String name, Long departmentId) {
		String query = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
		return userRepository.findAllByRoleAndActiveTrueOrderByFullNameAsc(UserRole.DOCTOR).stream()
				.filter(doctor -> query.isEmpty()
						|| doctor.getFullName().toLowerCase(Locale.ROOT).contains(query)
						|| doctor.getDepartment() != null
						&& doctor.getDepartment().getName().toLowerCase(Locale.ROOT).contains(query))
				.filter(doctor -> departmentId == null
						|| doctor.getDepartment() != null
						&& departmentId.equals(doctor.getDepartment().getId()))
				.map(DoctorResponse::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public List<DepartmentOptionResponse> findDepartments() {
		return departmentRepository.findAllByOrderByNameAsc().stream()
				.map(DepartmentOptionResponse::from)
				.toList();
	}

	public AppointmentResponse bookAppointment(String email, AppointmentRequest request) {
		CareUser patient = requireUser(email);
		CareUser doctor = userRepository.findByIdForUpdate(request.doctorId())
				.filter(user -> user.getRole() == UserRole.DOCTOR && user.isActive())
				.orElseThrow(() -> new IllegalArgumentException("The selected doctor is not available."));
		if (!doctor.isAvailable()) {
			throw new IllegalArgumentException("The selected doctor is currently unavailable.");
		}
		if (appointmentRepository.existsByDoctorIdAndScheduledAtAndStatusIn(
				doctor.getId(), request.scheduledAt(), ACTIVE_STATUSES)) {
			throw new IllegalArgumentException("That appointment time is already booked. Choose another time.");
		}

		Appointment appointment = new Appointment(
				patient, doctor, request.scheduledAt(), request.reason().trim());
		appointment.assignToken();
		return AppointmentResponse.from(appointmentRepository.save(appointment), null, null);
	}

	@Transactional(readOnly = true)
	public QueueTrackingResponse trackAppointment(String email, String token) {
		CareUser patient = requireUser(email);
		String normalizedToken = token == null ? "" : token.trim().toUpperCase(Locale.ROOT);
		Appointment appointment = appointmentRepository
				.findByTokenAndPatientId(normalizedToken, patient.getId())
				.orElseThrow(() -> new IllegalArgumentException(
						"We couldn't find an appointment with that token on your account. "
								+ "Check the token or sign in to the account that booked it."));

		if (!ACTIVE_STATUSES.contains(appointment.getStatus())) {
			return queueTrackingResponse(appointment, null, null, null);
		}

		LocalDate date = appointment.getScheduledAt().toLocalDate();
		List<Appointment> queue = appointmentRepository
				.findByDoctorIdAndScheduledAtBetweenOrderByScheduledAtAsc(
						appointment.getDoctor().getId(), date.atStartOfDay(), date.plusDays(1).atStartOfDay())
				.stream()
				.filter(visit -> ACTIVE_STATUSES.contains(visit.getStatus()))
				.toList();
		int positionIndex = queue.indexOf(appointment);
		if (positionIndex < 0) {
			throw new IllegalStateException("The appointment is missing from its active doctor queue.");
		}

		int averageMinutes = averageConsultationMinutes(appointment.getDoctor().getId());
		Integer estimatedWait = averageMinutes < 0
				? null
				: estimateWaitMinutes(queue.subList(0, positionIndex), averageMinutes);
		return queueTrackingResponse(appointment, positionIndex + 1, positionIndex, estimatedWait);
	}

	public AppointmentResponse cancelAppointment(String email, Long appointmentId) {
		CareUser patient = requireUser(email);
		Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
				.filter(visit -> visit.getPatient().getId().equals(patient.getId()))
				.orElseThrow(() -> new IllegalArgumentException("The appointment was not found."));
		if (appointment.getStatus() != AppointmentStatus.BOOKED) {
			throw new IllegalArgumentException("Only booked appointments can be cancelled.");
		}
		appointment.cancel();
		return AppointmentResponse.from(appointment, null, null);
	}

	public AppointmentResponse rescheduleAppointment(
			String email, Long appointmentId, AppointmentTimeRequest request) {
		Appointment current = requirePatientAppointment(email, appointmentId);
		CareUser doctor = userRepository.findByIdForUpdate(current.getDoctor().getId())
				.filter(user -> user.getRole() == UserRole.DOCTOR && user.isActive())
				.orElseThrow(() -> new IllegalArgumentException("The selected doctor is not available."));
		Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
				.filter(visit -> visit.getPatient().getEmail().equalsIgnoreCase(email)
						&& visit.getDoctor().getId().equals(doctor.getId()))
				.orElseThrow(() -> new IllegalArgumentException("The appointment was not found."));
		if (appointment.getStatus() != AppointmentStatus.BOOKED) {
			throw new IllegalArgumentException("Only booked appointments can be rescheduled.");
		}
		if (!doctor.isAvailable()) {
			throw new IllegalArgumentException("The selected doctor is currently unavailable.");
		}
		if (appointmentRepository.existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
				doctor.getId(), request.scheduledAt(), ACTIVE_STATUSES, appointmentId)) {
			throw new IllegalArgumentException("That appointment time is already booked. Choose another time.");
		}
		appointment.reschedule(request.scheduledAt());
		return AppointmentResponse.from(appointment, null, null);
	}

	public UserResponse updateProfile(String email, ProfileUpdateRequest request) {
		CareUser user = requireUser(email);
		user.updateProfile(request.fullName().trim(), request.mobileNumber().trim());
		return UserResponse.from(user);
	}

	@Transactional(readOnly = true)
	public DoctorDashboardResponse doctorDashboard(String email) {
		CareUser doctor = requireDoctor(email);
		LocalDateTime start = LocalDate.now().atStartOfDay();
		LocalDateTime end = start.plusDays(1);
		List<Appointment> today = appointmentRepository.findByDoctorIdAndScheduledAtBetweenOrderByScheduledAtAsc(
				doctor.getId(), start, end);
		int averageMinutes = averageConsultationMinutes(doctor.getId());
		List<Appointment> queue = today.stream()
				.filter(visit -> ACTIVE_STATUSES.contains(visit.getStatus()))
				.toList();

		return new DoctorDashboardResponse(
				today.stream().map(visit -> doctorAppointmentResponse(visit, queue, averageMinutes)).toList(),
				queue.size(),
				today.stream().filter(visit -> visit.getStatus() == AppointmentStatus.COMPLETED).count(),
				doctor.isAvailable(),
				averageMinutes < 0 ? null : (double) averageMinutes,
				appointmentRepository.findByDoctorIdAndStatusOrderByCompletedAtDesc(
								doctor.getId(), AppointmentStatus.COMPLETED).stream()
						.map(visit -> AppointmentResponse.from(visit, null, null))
						.toList());
	}

	public AppointmentResponse callNextPatient(String email) {
		CareUser doctor = requireDoctorForUpdate(email);
		LocalDateTime start = LocalDate.now().atStartOfDay();
		List<Appointment> appointments = appointmentRepository
				.findByDoctorIdAndScheduledAtBetweenOrderByScheduledAtAsc(doctor.getId(), start, start.plusDays(1));
		if (appointments.stream().anyMatch(visit -> visit.getStatus() == AppointmentStatus.IN_PROGRESS)) {
			throw new IllegalArgumentException("Complete the current consultation before calling another patient.");
		}
		Appointment next = appointments.stream()
				.filter(visit -> visit.getStatus() == AppointmentStatus.BOOKED)
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("There are no booked patients waiting today."));
		next.start();
		return AppointmentResponse.from(next, 1, null);
	}

	public AppointmentResponse completeConsultation(String email, Long appointmentId) {
		CareUser doctor = requireDoctor(email);
		Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
				.filter(visit -> visit.getDoctor().getId().equals(doctor.getId()))
				.orElseThrow(() -> new IllegalArgumentException("The appointment was not found."));
		if (appointment.getStatus() != AppointmentStatus.IN_PROGRESS) {
			throw new IllegalArgumentException("Only an in-progress consultation can be completed.");
		}
		appointment.complete();
		return AppointmentResponse.from(appointment, null, null);
	}

	public boolean updateAvailability(String email, AvailabilityRequest request) {
		CareUser doctor = requireDoctorForUpdate(email);
		doctor.setAvailable(request.available());
		return doctor.isAvailable();
	}

	@Transactional(readOnly = true)
	public AdminDashboardResponse adminDashboard() {
		LocalDateTime start = LocalDate.now().atStartOfDay();
		LocalDateTime end = start.plusDays(1);
		List<Appointment> queue = appointmentRepository.findByStatusInAndScheduledAtBetweenOrderByScheduledAtAsc(
				ACTIVE_STATUSES, start, end);
		long waitCount = appointmentRepository.countByStatusInAndScheduledAtBetween(ACTIVE_STATUSES, start, end);
		List<Integer> providerAverages = userRepository.findAllByRoleAndActiveTrueOrderByFullNameAsc(UserRole.DOCTOR)
				.stream()
				.map(doctor -> averageConsultationMinutes(doctor.getId()))
				.filter(minutes -> minutes >= 0)
				.toList();
		Double average = providerAverages.isEmpty()
				? null
				: providerAverages.stream().mapToInt(Integer::intValue).average().orElseThrow();
		Map<Long, List<Appointment>> queueByDoctor = queue.stream()
				.collect(java.util.stream.Collectors.groupingBy(
						visit -> visit.getDoctor().getId(), java.util.LinkedHashMap::new,
						java.util.stream.Collectors.toList()));
		List<Integer> waitEstimates = new ArrayList<>();
		queueByDoctor.forEach((doctorId, visits) -> {
			int consultationMinutes = averageConsultationMinutes(doctorId);
			if (consultationMinutes >= 0) {
				for (int index = 0; index < visits.size(); index++) {
					waitEstimates.add(index * consultationMinutes);
				}
			}
		});
		Double averageWait = waitEstimates.isEmpty()
				? null
				: waitEstimates.stream().mapToInt(Integer::intValue).average().orElseThrow();

		return new AdminDashboardResponse(
				userRepository.countByRole(UserRole.PATIENT),
				userRepository.countByRole(UserRole.DOCTOR),
				appointmentRepository.count(),
				waitCount,
				average,
				averageWait,
				departmentRepository.findAllByOrderByNameAsc().stream().map(DepartmentResponse::from).toList(),
				queue.stream().map(this::adminAppointmentResponse).toList());
	}

	@Transactional(readOnly = true)
	public List<AppointmentResponse> adminAppointments() {
		return appointmentRepository.findAllByOrderByScheduledAtDesc().stream()
				.map(this::adminAppointmentResponse)
				.toList();
	}

	public AppointmentResponse cancelAdminAppointment(Long appointmentId) {
		Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
				.orElseThrow(() -> new IllegalArgumentException("The appointment was not found."));
		if (appointment.getStatus() != AppointmentStatus.BOOKED) {
			throw new IllegalArgumentException("Only booked appointments can be cancelled.");
		}
		appointment.cancel();
		return adminAppointmentResponse(appointment);
	}

	public AppointmentResponse rescheduleAdminAppointment(
			Long appointmentId, AppointmentTimeRequest request) {
		Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
				.filter(visit -> visit.getStatus() == AppointmentStatus.BOOKED)
				.orElseThrow(() -> new IllegalArgumentException(
						"Only booked appointments can be rescheduled."));
		if (appointmentRepository.existsByDoctorIdAndScheduledAtAndStatusInAndIdNot(
				appointment.getDoctor().getId(),
				request.scheduledAt(),
				ACTIVE_STATUSES,
				appointmentId)) {
			throw new IllegalArgumentException("That appointment time is already booked. Choose another time.");
		}
		appointment.reschedule(request.scheduledAt());
		return adminAppointmentResponse(appointment);
	}

	public boolean updateDoctorAvailability(Long doctorId, AvailabilityRequest request) {
		CareUser doctor = userRepository.findByIdForUpdate(doctorId)
				.filter(user -> user.getRole() == UserRole.DOCTOR)
				.orElseThrow(() -> new IllegalArgumentException("The doctor account was not found."));
		doctor.setAvailable(request.available());
		return doctor.isAvailable();
	}

	public DepartmentResponse createDepartment(DepartmentRequest request) {
		String name = request.name().trim();
		if (departmentRepository.existsByNameIgnoreCase(name)) {
			throw new IllegalArgumentException("A department with this name already exists.");
		}
		return DepartmentResponse.from(departmentRepository.save(
				new Department(name, request.description() == null
						? null : request.description().trim())));
	}

	public DoctorResponse assignDepartment(Long doctorId, Long departmentId) {
		CareUser doctor = userRepository.findById(doctorId)
				.filter(user -> user.getRole() == UserRole.DOCTOR)
				.orElseThrow(() -> new IllegalArgumentException("The doctor account was not found."));
		Department department = departmentRepository.findById(departmentId)
				.orElseThrow(() -> new IllegalArgumentException("The department was not found."));
		doctor.setDepartment(department);
		return DoctorResponse.from(doctor);
	}

	public UserResponse updateAccountStatus(Long userId, AccountStatusRequest request) {
		CareUser user = userRepository.findById(userId)
				.orElseThrow(() -> new IllegalArgumentException("The user account was not found."));
		if (user.getRole() == UserRole.ADMIN) {
			throw new IllegalArgumentException("Administrator accounts cannot be disabled here.");
		}
		user.setActive(request.active());
		return UserResponse.from(user);
	}

	private AppointmentResponse patientAppointmentResponse(Appointment appointment) {
		LocalDateTime start = appointment.getScheduledAt().toLocalDate().atStartOfDay();
		List<Appointment> queue = appointmentRepository
				.findByDoctorIdAndScheduledAtBetweenOrderByScheduledAtAsc(
						appointment.getDoctor().getId(), start, start.plusDays(1))
				.stream()
				.filter(visit -> ACTIVE_STATUSES.contains(visit.getStatus()))
				.toList();
		int index = queue.indexOf(appointment);
		Integer position = index < 0 ? null : index + 1;
		int average = averageConsultationMinutes(appointment.getDoctor().getId());
		Integer wait = position == null || average < 0 ? null : (position - 1) * average;
		return AppointmentResponse.from(appointment, position, wait);
	}

	private AppointmentResponse doctorAppointmentResponse(
			Appointment appointment, List<Appointment> queue, int averageMinutes) {
		int index = queue.indexOf(appointment);
		Integer position = index < 0 ? null : index + 1;
		Integer wait = position == null || averageMinutes < 0 ? null : (position - 1) * averageMinutes;
		return AppointmentResponse.from(appointment, position, wait);
	}

	private AppointmentResponse adminAppointmentResponse(Appointment appointment) {
		return AppointmentResponse.from(appointment, null, null);
	}

	private int averageConsultationMinutes(Long doctorId) {
		LocalDateTime cutoff = LocalDateTime.now().minusDays(30);
		List<Appointment> completed = appointmentRepository.findByDoctorIdAndStatusAndCompletedAtAfter(
				doctorId, AppointmentStatus.COMPLETED, cutoff);
		List<Long> durations = completed.stream()
				.filter(visit -> visit.getStartedAt() != null && visit.getCompletedAt() != null)
				.map(visit -> Duration.between(visit.getStartedAt(), visit.getCompletedAt()).toMinutes())
				.filter(minutes -> minutes > 0)
				.toList();
		return durations.isEmpty()
				? -1
				: (int) Math.round(durations.stream().mapToLong(Long::longValue).average().orElseThrow());
	}

	private int estimateWaitMinutes(List<Appointment> appointmentsAhead, int averageMinutes) {
		return appointmentsAhead.stream()
				.mapToInt(appointment -> {
					if (appointment.getStatus() != AppointmentStatus.IN_PROGRESS
							|| appointment.getStartedAt() == null) {
						return averageMinutes;
					}
					long elapsedMinutes = Math.max(
							0, Duration.between(appointment.getStartedAt(), LocalDateTime.now()).toMinutes());
					return (int) Math.max(0, averageMinutes - elapsedMinutes);
				})
				.sum();
	}

	private QueueTrackingResponse queueTrackingResponse(
			Appointment appointment,
			Integer position,
			Integer patientsAhead,
			Integer estimatedWaitMinutes) {
		return new QueueTrackingResponse(
				appointment.getToken(),
				appointment.getDoctor().getFullName(),
				appointment.getDoctor().getDepartment() == null
						? "Unassigned" : appointment.getDoctor().getDepartment().getName(),
				appointment.getScheduledAt(),
				appointment.getStatus(),
				position,
				patientsAhead,
				estimatedWaitMinutes);
	}

	private Appointment requirePatientAppointment(String email, Long appointmentId) {
		CareUser patient = requireUser(email);
		return appointmentRepository.findById(appointmentId)
				.filter(visit -> visit.getPatient().getId().equals(patient.getId()))
				.orElseThrow(() -> new IllegalArgumentException("The appointment was not found."));
	}

	private CareUser requireDoctor(String email) {
		CareUser doctor = requireUser(email);
		if (doctor.getRole() != UserRole.DOCTOR) {
			throw new IllegalArgumentException("A doctor account is required.");
		}
		return doctor;
	}

	private CareUser requireDoctorForUpdate(String email) {
		CareUser current = requireDoctor(email);
		CareUser doctor = userRepository.findByIdForUpdate(current.getId())
				.orElseThrow(() -> new IllegalArgumentException("A doctor account is required."));
		if (doctor.getRole() != UserRole.DOCTOR || !doctor.isActive()) {
			throw new IllegalArgumentException("A doctor account is required.");
		}
		return doctor;
	}

	private CareUser requireUser(String email) {
		CareUser user = userRepository.findByEmailIgnoreCase(email)
				.orElseThrow(() -> new IllegalArgumentException("User account was not found."));
		if (!user.isActive()) {
			throw new InactiveAccountException();
		}
		return user;
	}
}
