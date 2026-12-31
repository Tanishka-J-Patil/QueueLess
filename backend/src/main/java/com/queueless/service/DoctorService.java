package com.queueless.service;

import com.queueless.dto.DoctorResponse;
import com.queueless.dto.DoctorResponse.AvailabilityItem;
import com.queueless.dto.DoctorResponse.CreateDoctorRequest;
import com.queueless.dto.DoctorResponse.SlotResponse;
import com.queueless.dto.DoctorResponse.UpdateAvailabilityRequest;
import com.queueless.dto.DoctorResponse.UpdateDoctorRequest;
import com.queueless.entity.Appointment;
import com.queueless.entity.Clinic;
import com.queueless.entity.Doctor;
import com.queueless.entity.DoctorAvailability;
import com.queueless.entity.User;
import com.queueless.enums.Role;
import com.queueless.exception.ApiException;
import com.queueless.repository.AppointmentRepository;
import com.queueless.repository.DoctorAvailabilityRepository;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.UserRepository;
import com.queueless.security.AuthenticatedUser;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DoctorService {

    private final DoctorRepository doctorRepository;
    private final UserRepository userRepository;
    private final DoctorAvailabilityRepository availabilityRepository;
    private final AppointmentRepository appointmentRepository;
    private final ClinicService clinicService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public DoctorService(
            DoctorRepository doctorRepository,
            UserRepository userRepository,
            DoctorAvailabilityRepository availabilityRepository,
            AppointmentRepository appointmentRepository,
            ClinicService clinicService,
            PasswordEncoder passwordEncoder,
            Clock clock
    ) {
        this.doctorRepository = doctorRepository;
        this.userRepository = userRepository;
        this.availabilityRepository = availabilityRepository;
        this.appointmentRepository = appointmentRepository;
        this.clinicService = clinicService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<DoctorResponse> listPublicDoctors(Pageable pageable) {
        return doctorRepository.findByActiveTrueOrderByIdAsc(pageable)
                .map(DoctorResponse::from);
    }

    @Transactional(readOnly = true)
    public List<DoctorResponse> listAllDoctors() {
        return doctorRepository.findAll().stream()
                .map(DoctorResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public DoctorResponse getDoctor(Long doctorId) {
        return DoctorResponse.from(findDoctor(doctorId));
    }

    @Transactional
    public DoctorResponse createDoctor(CreateDoctorRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "An account with this email already exists");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        User user = userRepository.save(new User(
                request.name().trim(),
                email,
                passwordEncoder.encode(request.password()),
                Role.DOCTOR,
                true,
                now
        ));
        Doctor doctor = doctorRepository.save(new Doctor(
                user,
                request.specialization().trim(),
                trimOrNull(request.contactNumber()),
                request.defaultConsultationMinutes(),
                true,
                now
        ));
        return DoctorResponse.from(doctor);
    }

    @Transactional
    public DoctorResponse updateDoctor(Long doctorId, UpdateDoctorRequest request) {
        Doctor doctor = findDoctor(doctorId);
        doctor.getUser().setName(request.name().trim());
        doctor.setSpecialization(request.specialization().trim());
        doctor.setContactNumber(trimOrNull(request.contactNumber()));
        doctor.setDefaultConsultationMinutes(request.defaultConsultationMinutes());
        return DoctorResponse.from(doctor);
    }

    @Transactional
    public DoctorResponse setActive(Long doctorId, boolean active) {
        Doctor doctor = findDoctor(doctorId);
        doctor.setActive(active);
        doctor.getUser().setActive(active);
        return DoctorResponse.from(doctor);
    }

    @Transactional(readOnly = true)
    public List<AvailabilityItem> getAvailability(Long doctorId) {
        findDoctor(doctorId);
        return availabilityRepository.findByDoctorIdOrderByDayOfWeekAsc(doctorId).stream()
                .map(a -> new AvailabilityItem(a.getDayOfWeek(), a.getStartTime(), a.getEndTime(), a.isAvailable()))
                .toList();
    }

    @Transactional
    public List<AvailabilityItem> updateAvailability(
            Long doctorId,
            UpdateAvailabilityRequest request,
            AuthenticatedUser actor
    ) {
        Doctor doctor = findDoctor(doctorId);
        if (actor.role() == Role.DOCTOR && !doctor.getUser().getId().equals(actor.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Doctors may only update their own availability");
        }
        Set<java.time.DayOfWeek> seen = new HashSet<>();
        LocalDateTime now = LocalDateTime.now(clock);
        List<AvailabilityItem> result = new ArrayList<>();
        for (AvailabilityItem item : request.items()) {
            if (!seen.add(item.dayOfWeek())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "DUPLICATE_DAY", "Duplicate day of week: " + item.dayOfWeek());
            }
            if (!item.startTime().isBefore(item.endTime())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_HOURS", "Start time must be before end time");
            }
            DoctorAvailability entry = availabilityRepository
                    .findByDoctorIdAndDayOfWeek(doctorId, item.dayOfWeek())
                    .orElseGet(() -> new DoctorAvailability(
                            doctor,
                            item.dayOfWeek(),
                            item.startTime(),
                            item.endTime(),
                            item.available(),
                            now
                    ));
            entry.setStartTime(item.startTime());
            entry.setEndTime(item.endTime());
            entry.setAvailable(item.available());
            DoctorAvailability saved = availabilityRepository.save(entry);
            result.add(new AvailabilityItem(saved.getDayOfWeek(), saved.getStartTime(), saved.getEndTime(), saved.isAvailable()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<SlotResponse> getAvailableSlots(Long doctorId, LocalDate date) {
        Doctor doctor = findDoctor(doctorId);
        if (!doctor.isActive()) {
            return List.of();
        }
        LocalDate today = LocalDate.now(clock);
        if (date.isBefore(today) || date.isAfter(today.plusDays(30))) {
            return List.of();
        }
        DoctorAvailability availability = availabilityRepository
                .findByDoctorIdAndDayOfWeek(doctorId, date.getDayOfWeek())
                .orElse(null);
        if (availability == null || !availability.isAvailable()) {
            return List.of();
        }
        Clinic clinic = clinicService.getRequiredClinicEntity();
        int slotMinutes = clinic.getSlotMinutes();
        LocalTime windowStart = availability.getStartTime().isAfter(clinic.getOpeningTime())
                ? availability.getStartTime()
                : clinic.getOpeningTime();
        LocalTime windowEnd = availability.getEndTime().isBefore(clinic.getClosingTime())
                ? availability.getEndTime()
                : clinic.getClosingTime();

        Set<LocalTime> taken = appointmentRepository
                .findByDoctorIdAndAppointmentDateAndStatusIn(doctorId, date, AppointmentStatusTransitions.ACTIVE_STATUSES)
                .stream()
                .map(Appointment::getStartTime)
                .filter(t -> t != null)
                .collect(Collectors.toSet());

        LocalTime nowTime = LocalTime.now(clock);
        List<SlotResponse> slots = new ArrayList<>();
        LocalTime cursor = clinic.getOpeningTime();
        while (!cursor.plusMinutes(slotMinutes).isAfter(clinic.getClosingTime())) {
            LocalTime slotEnd = cursor.plusMinutes(slotMinutes);
            if (!cursor.isBefore(windowStart) && !slotEnd.isAfter(windowEnd)) {
                boolean isPast = date.equals(today) && !cursor.isAfter(nowTime);
                boolean isFree = !taken.contains(cursor) && !isPast;
                slots.add(new SlotResponse(cursor, slotEnd, isFree));
            }
            cursor = slotEnd;
        }
        return slots;
    }

    public Doctor findDoctor(Long doctorId) {
        return doctorRepository.findById(doctorId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCTOR_NOT_FOUND", "Doctor not found"));
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
