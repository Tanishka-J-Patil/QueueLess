package com.queueless.service;

import com.queueless.dto.AdminDtos.CreateReceptionistRequest;
import com.queueless.dto.AdminDtos.DailyReportResponse;
import com.queueless.dto.AdminDtos.DashboardResponse;
import com.queueless.dto.UserResponse;
import com.queueless.entity.Appointment;
import com.queueless.entity.QueueEntry;
import com.queueless.entity.User;
import com.queueless.enums.AppointmentStatus;
import com.queueless.enums.BookingType;
import com.queueless.enums.Role;
import com.queueless.exception.ApiException;
import com.queueless.repository.AppointmentRepository;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.PatientRepository;
import com.queueless.repository.QueueEntryRepository;
import com.queueless.repository.UserRepository;
import com.queueless.security.AuthenticatedUser;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;
    private final QueueEntryRepository queueEntryRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public AdminService(
            UserRepository userRepository,
            DoctorRepository doctorRepository,
            PatientRepository patientRepository,
            AppointmentRepository appointmentRepository,
            QueueEntryRepository queueEntryRepository,
            PasswordEncoder passwordEncoder,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.doctorRepository = doctorRepository;
        this.patientRepository = patientRepository;
        this.appointmentRepository = appointmentRepository;
        this.queueEntryRepository = queueEntryRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard() {
        LocalDate today = LocalDate.now(clock);
        Map<AppointmentStatus, Long> counts = buildStatusCounts(today);
        List<QueueEntry> entries = queueEntryRepository.findByQueueDate(today);
        Double avgWait = averageWaitMinutes(entries);

        return new DashboardResponse(
                doctorRepository.count(),
                doctorRepository.countByActiveTrue(),
                userRepository.countByRole(Role.RECEPTIONIST),
                patientRepository.count(),
                counts,
                avgWait
        );
    }

    @Transactional(readOnly = true)
    public DailyReportResponse getDailyReport(LocalDate date) {
        List<Appointment> appointments = appointmentRepository.findByAppointmentDate(date);
        Map<AppointmentStatus, Long> counts = new EnumMap<>(AppointmentStatus.class);
        for (AppointmentStatus s : AppointmentStatus.values()) {
            counts.put(s, 0L);
        }
        long online = 0;
        long walkIn = 0;
        for (Appointment a : appointments) {
            counts.put(a.getStatus(), counts.get(a.getStatus()) + 1);
            if (a.getBookingType() == BookingType.WALK_IN) {
                walkIn++;
            } else {
                online++;
            }
        }

        List<QueueEntry> entries = queueEntryRepository.findByQueueDate(date);
        Double avgWait = averageWaitMinutes(entries);
        Double avgConsult = averageConsultationMinutes(entries);

        return new DailyReportResponse(date, appointments.size(), online, walkIn, counts, avgWait, avgConsult);
    }

    @Transactional
    public UserResponse createReceptionist(CreateReceptionistRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "An account with this email already exists");
        }
        User user = userRepository.save(new User(
                request.name().trim(),
                email,
                passwordEncoder.encode(request.password()),
                Role.RECEPTIONIST,
                true,
                LocalDateTime.now(clock)
        ));
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> listUsers(Pageable pageable) {
        return userRepository.findAllByOrderByCreatedAtDesc(pageable).map(UserResponse::from);
    }

    @Transactional
    public UserResponse setUserActive(Long userId, boolean active, AuthenticatedUser actor) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));
        if (!active && user.getId().equals(actor.userId())) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_DEACTIVATE_SELF", "You cannot deactivate your own admin account");
        }
        user.setActive(active);
        if (user.getRole() == Role.DOCTOR) {
            doctorRepository.findByUserId(user.getId()).ifPresent(d -> d.setActive(active));
        }
        return UserResponse.from(userRepository.save(user));
    }

    private Map<AppointmentStatus, Long> buildStatusCounts(LocalDate date) {
        Map<AppointmentStatus, Long> counts = new EnumMap<>(AppointmentStatus.class);
        for (AppointmentStatus status : AppointmentStatus.values()) {
            counts.put(status, appointmentRepository.countByAppointmentDateAndStatus(date, status));
        }
        return counts;
    }

    private Double averageWaitMinutes(List<QueueEntry> entries) {
        List<Long> waits = entries.stream()
                .filter(e -> e.getCheckInTime() != null && e.getServingStartTime() != null)
                .map(e -> Math.max(0L, Duration.between(e.getCheckInTime(), e.getServingStartTime()).toMinutes()))
                .toList();
        if (waits.isEmpty()) {
            return null;
        }
        double avg = waits.stream().mapToLong(Long::longValue).average().orElse(0.0);
        return Math.round(avg * 10.0) / 10.0;
    }

    private Double averageConsultationMinutes(List<QueueEntry> entries) {
        List<Long> durations = entries.stream()
                .filter(e -> e.getServingStartTime() != null && e.getCompletedTime() != null)
                .map(e -> Math.max(0L, Duration.between(e.getServingStartTime(), e.getCompletedTime()).toMinutes()))
                .toList();
        if (durations.isEmpty()) {
            return null;
        }
        double avg = durations.stream().mapToLong(Long::longValue).average().orElse(0.0);
        return Math.round(avg * 10.0) / 10.0;
    }
}
