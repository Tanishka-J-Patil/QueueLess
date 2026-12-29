package com.queueless.service;

import com.queueless.dto.AppointmentResponse;
import com.queueless.dto.AppointmentResponse.CreateAppointmentRequest;
import com.queueless.dto.AppointmentResponse.RescheduleRequest;
import com.queueless.entity.Appointment;
import com.queueless.entity.Clinic;
import com.queueless.entity.Doctor;
import com.queueless.entity.DoctorAvailability;
import com.queueless.entity.Patient;
import com.queueless.entity.QueueEntry;
import com.queueless.enums.AppointmentStatus;
import com.queueless.enums.BookingType;
import com.queueless.enums.Role;
import com.queueless.exception.ApiException;
import com.queueless.repository.AppointmentRepository;
import com.queueless.repository.DoctorAvailabilityRepository;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.PatientRepository;
import com.queueless.repository.QueueEntryRepository;
import com.queueless.security.AuthenticatedUser;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;
    private final DoctorAvailabilityRepository availabilityRepository;
    private final QueueEntryRepository queueEntryRepository;
    private final ClinicService clinicService;
    private final Clock clock;

    public AppointmentService(
            AppointmentRepository appointmentRepository,
            DoctorRepository doctorRepository,
            PatientRepository patientRepository,
            DoctorAvailabilityRepository availabilityRepository,
            QueueEntryRepository queueEntryRepository,
            ClinicService clinicService,
            Clock clock
    ) {
        this.appointmentRepository = appointmentRepository;
        this.doctorRepository = doctorRepository;
        this.patientRepository = patientRepository;
        this.availabilityRepository = availabilityRepository;
        this.queueEntryRepository = queueEntryRepository;
        this.clinicService = clinicService;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AppointmentResponse book(CreateAppointmentRequest request, AuthenticatedUser actor) {
        if (actor.role() != Role.PATIENT && actor.role() != Role.RECEPTIONIST) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only patients or receptionists can book appointments");
        }

        // Consistent lock order: doctor first, then patient
        Doctor doctor = doctorRepository.findByIdForUpdate(request.doctorId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCTOR_NOT_FOUND", "Doctor not found"));

        Patient patient = resolveBookingPatientForUpdate(request.patientId(), actor);
        Clinic clinic = clinicService.getRequiredClinicEntity();

        LocalTime endTime = validateBookingSlot(
                doctor,
                patient,
                clinic,
                request.appointmentDate(),
                request.startTime(),
                null
        );

        LocalDateTime now = LocalDateTime.now(clock);
        Appointment appointment = new Appointment(
                patient,
                doctor,
                clinic,
                request.appointmentDate(),
                request.startTime(),
                endTime,
                AppointmentStatus.BOOKED,
                BookingType.ONLINE,
                now,
                now
        );
        return AppointmentResponse.from(appointmentRepository.save(appointment));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AppointmentResponse reschedule(Long appointmentId, RescheduleRequest request, AuthenticatedUser actor) {
        if (actor.role() != Role.PATIENT && actor.role() != Role.RECEPTIONIST) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only patients or receptionists can reschedule appointments");
        }

        Appointment existing = findAppointment(appointmentId);
        Long doctorId = existing.getDoctor().getId();
        Long patientId = existing.getPatient().getId();

        // Lock order: doctor first, then patient
        Doctor doctor = doctorRepository.findByIdForUpdate(doctorId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCTOR_NOT_FOUND", "Doctor not found"));
        Patient patient = patientRepository.findByIdForUpdate(patientId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PATIENT_NOT_FOUND", "Patient not found"));

        Appointment appointment = findAppointment(appointmentId);
        assertCanModify(appointment, actor);

        if (appointment.getStatus() != AppointmentStatus.BOOKED) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_RESCHEDULE", "Only BOOKED appointments can be rescheduled");
        }

        Clinic clinic = clinicService.getRequiredClinicEntity();
        LocalTime endTime = validateBookingSlot(
                doctor,
                patient,
                clinic,
                request.appointmentDate(),
                request.startTime(),
                appointment.getId()
        );

        appointment.setAppointmentDate(request.appointmentDate());
        appointment.setStartTime(request.startTime());
        appointment.setEndTime(endTime);
        appointment.setUpdatedAt(LocalDateTime.now(clock));
        return AppointmentResponse.from(appointmentRepository.save(appointment));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AppointmentResponse cancel(Long appointmentId, AuthenticatedUser actor) {
        if (actor.role() != Role.PATIENT && actor.role() != Role.RECEPTIONIST) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only patients or receptionists can cancel appointments");
        }

        Appointment existing = findAppointment(appointmentId);
        doctorRepository.findByIdForUpdate(existing.getDoctor().getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCTOR_NOT_FOUND", "Doctor not found"));

        Appointment appointment = findAppointment(appointmentId);
        assertCanModify(appointment, actor);

        AppointmentStatusTransitions.assertAllowed(appointment.getStatus(), AppointmentStatus.CANCELLED);
        appointment.setStatus(AppointmentStatus.CANCELLED);
        appointment.setUpdatedAt(LocalDateTime.now(clock));

        QueueEntry entry = queueEntryRepository.findByAppointmentId(appointment.getId()).orElse(null);
        if (entry != null) {
            AppointmentStatusTransitions.assertAllowed(entry.getStatus(), AppointmentStatus.CANCELLED);
            entry.setStatus(AppointmentStatus.CANCELLED);
            queueEntryRepository.save(entry);
        }

        return AppointmentResponse.from(appointmentRepository.save(appointment));
    }

    @Transactional(readOnly = true)
    public AppointmentResponse getById(Long appointmentId, AuthenticatedUser actor) {
        Appointment appointment = findAppointment(appointmentId);
        assertCanView(appointment, actor);
        return AppointmentResponse.from(appointment);
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponse> getMyAppointments(AuthenticatedUser actor, Pageable pageable) {
        Patient patient = patientRepository.findByUserId(actor.userId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PATIENT_NOT_FOUND", "Patient profile not found"));
        return appointmentRepository
                .findByPatientIdOrderByAppointmentDateDescStartTimeDescIdDesc(patient.getId(), pageable)
                .map(AppointmentResponse::from);
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponse> getByDate(LocalDate date, Pageable pageable) {
        return appointmentRepository
                .findByAppointmentDateOrderByStartTimeAscIdAsc(date, pageable)
                .map(AppointmentResponse::from);
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> getDoctorAppointments(Long doctorId, LocalDate date, AuthenticatedUser actor) {
        Doctor doctor = doctorRepository.findById(doctorId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCTOR_NOT_FOUND", "Doctor not found"));
        if (actor.role() == Role.DOCTOR && !doctor.getUser().getId().equals(actor.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Doctors may only view their own appointments");
        }
        return appointmentRepository
                .findByDoctorIdAndAppointmentDateOrderByStartTimeAscIdAsc(doctorId, date)
                .stream()
                .map(AppointmentResponse::from)
                .toList();
    }

    private LocalTime validateBookingSlot(
            Doctor doctor,
            Patient patient,
            Clinic clinic,
            LocalDate date,
            LocalTime startTime,
            Long excludeAppointmentId
    ) {
        if (!doctor.isActive()) {
            throw new ApiException(HttpStatus.CONFLICT, "DOCTOR_INACTIVE", "Doctor is currently inactive");
        }

        LocalDate today = LocalDate.now(clock);
        LocalTime nowTime = LocalTime.now(clock);
        if (date.isBefore(today) || (date.equals(today) && !startTime.isAfter(nowTime))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAST_SLOT", "Cannot book an appointment in the past");
        }
        if (date.isAfter(today.plusDays(30))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DATE_TOO_FAR", "Appointments can only be booked up to 30 days ahead");
        }

        int slotMinutes = clinic.getSlotMinutes();
        long minutesFromOpen = Duration.between(clinic.getOpeningTime(), startTime).toMinutes();
        if (startTime.getSecond() != 0 || startTime.getNano() != 0 || minutesFromOpen < 0 || minutesFromOpen % slotMinutes != 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SLOT_BOUNDARY", "Start time must align to clinic slot boundaries");
        }

        LocalTime endTime = startTime.plusMinutes(slotMinutes);
        if (startTime.isBefore(clinic.getOpeningTime()) || endTime.isAfter(clinic.getClosingTime())) {
            throw new ApiException(HttpStatus.CONFLICT, "OUTSIDE_CLINIC_HOURS", "Slot is outside clinic hours");
        }

        DoctorAvailability availability = availabilityRepository
                .findByDoctorIdAndDayOfWeek(doctor.getId(), date.getDayOfWeek())
                .orElse(null);
        if (availability == null || !availability.isAvailable()) {
            throw new ApiException(HttpStatus.CONFLICT, "DOCTOR_UNAVAILABLE", "Doctor is not available on " + date.getDayOfWeek());
        }
        if (startTime.isBefore(availability.getStartTime()) || endTime.isAfter(availability.getEndTime())) {
            throw new ApiException(HttpStatus.CONFLICT, "OUTSIDE_DOCTOR_HOURS", "Slot is outside doctor availability");
        }

        List<Appointment> doctorActive = appointmentRepository
                .findByDoctorIdAndAppointmentDateAndStatusIn(doctor.getId(), date, AppointmentStatusTransitions.ACTIVE_STATUSES);
        boolean slotTaken = doctorActive.stream()
                .filter(a -> !a.getId().equals(excludeAppointmentId))
                .anyMatch(a -> startTime.equals(a.getStartTime()));
        if (slotTaken) {
            throw new ApiException(HttpStatus.CONFLICT, "SLOT_TAKEN", "Selected slot is already booked");
        }

        List<Appointment> patientActive = appointmentRepository
                .findByPatientIdAndAppointmentDateAndStatusIn(patient.getId(), date, AppointmentStatusTransitions.ACTIVE_STATUSES);
        boolean overlaps = patientActive.stream()
                .filter(a -> !a.getId().equals(excludeAppointmentId))
                .filter(a -> a.getStartTime() != null && a.getEndTime() != null)
                .anyMatch(a -> startTime.isBefore(a.getEndTime()) && endTime.isAfter(a.getStartTime()));
        if (overlaps) {
            throw new ApiException(HttpStatus.CONFLICT, "PATIENT_OVERLAP", "Patient already has an overlapping active appointment");
        }

        return endTime;
    }

    private Patient resolveBookingPatientForUpdate(Long requestedPatientId, AuthenticatedUser actor) {
        if (actor.role() == Role.PATIENT) {
            Patient own = patientRepository.findByUserId(actor.userId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PATIENT_NOT_FOUND", "Patient profile not found"));
            if (requestedPatientId != null && !own.getId().equals(requestedPatientId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Patients can only book for themselves");
            }
            return patientRepository.findByIdForUpdate(own.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PATIENT_NOT_FOUND", "Patient profile not found"));
        }
        if (requestedPatientId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PATIENT_REQUIRED", "patientId is required when booking as receptionist");
        }
        return patientRepository.findByIdForUpdate(requestedPatientId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PATIENT_NOT_FOUND", "Patient not found"));
    }

    private Appointment findAppointment(Long id) {
        return appointmentRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND", "Appointment not found"));
    }

    private void assertCanModify(Appointment appointment, AuthenticatedUser actor) {
        if (actor.role() == Role.PATIENT) {
            if (appointment.getPatient().getUser() == null
                    || !appointment.getPatient().getUser().getId().equals(actor.userId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You cannot modify another patient's appointment");
            }
        }
    }

    private void assertCanView(Appointment appointment, AuthenticatedUser actor) {
        switch (actor.role()) {
            case ADMIN, RECEPTIONIST -> { }
            case PATIENT -> {
                if (appointment.getPatient().getUser() == null
                        || !appointment.getPatient().getUser().getId().equals(actor.userId())) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You cannot view another patient's appointment");
                }
            }
            case DOCTOR -> {
                if (!appointment.getDoctor().getUser().getId().equals(actor.userId())) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You cannot view another doctor's appointment");
                }
            }
        }
    }
}
