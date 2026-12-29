package com.queueless.service;

import com.queueless.dto.AppointmentResponse;
import com.queueless.dto.QueueDtos.MyQueueStatusResponse;
import com.queueless.dto.QueueDtos.QueueEntryResponse;
import com.queueless.dto.QueueDtos.ReorderRequest;
import com.queueless.dto.QueueDtos.WalkInRequest;
import com.queueless.dto.WaitingTimeResponse;
import com.queueless.entity.Appointment;
import com.queueless.entity.Clinic;
import com.queueless.entity.ConsultationRecord;
import com.queueless.entity.Doctor;
import com.queueless.entity.DoctorAvailability;
import com.queueless.entity.Patient;
import com.queueless.entity.QueueEntry;
import com.queueless.entity.TokenCounter;
import com.queueless.entity.TokenCounterId;
import com.queueless.enums.AppointmentStatus;
import com.queueless.enums.BookingType;
import com.queueless.enums.Role;
import com.queueless.exception.ApiException;
import com.queueless.repository.AppointmentRepository;
import com.queueless.repository.ConsultationRecordRepository;
import com.queueless.repository.DoctorAvailabilityRepository;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.PatientRepository;
import com.queueless.repository.QueueEntryRepository;
import com.queueless.repository.TokenCounterRepository;
import com.queueless.security.AuthenticatedUser;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QueueService {

    private final QueueEntryRepository queueEntryRepository;
    private final AppointmentRepository appointmentRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;
    private final DoctorAvailabilityRepository availabilityRepository;
    private final TokenCounterRepository tokenCounterRepository;
    private final ConsultationRecordRepository consultationRecordRepository;
    private final ClinicService clinicService;
    private final WaitingTimeService waitingTimeService;
    private final Clock clock;

    public QueueService(
            QueueEntryRepository queueEntryRepository,
            AppointmentRepository appointmentRepository,
            DoctorRepository doctorRepository,
            PatientRepository patientRepository,
            DoctorAvailabilityRepository availabilityRepository,
            TokenCounterRepository tokenCounterRepository,
            ConsultationRecordRepository consultationRecordRepository,
            ClinicService clinicService,
            WaitingTimeService waitingTimeService,
            Clock clock
    ) {
        this.queueEntryRepository = queueEntryRepository;
        this.appointmentRepository = appointmentRepository;
        this.doctorRepository = doctorRepository;
        this.patientRepository = patientRepository;
        this.availabilityRepository = availabilityRepository;
        this.tokenCounterRepository = tokenCounterRepository;
        this.consultationRecordRepository = consultationRecordRepository;
        this.clinicService = clinicService;
        this.waitingTimeService = waitingTimeService;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QueueEntryResponse checkIn(Long appointmentId, AuthenticatedUser actor) {
        if (actor.role() != Role.PATIENT && actor.role() != Role.RECEPTIONIST) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only patients or receptionists can check in");
        }

        Appointment existing = findAppointment(appointmentId);
        Doctor doctor = lockDoctor(existing.getDoctor().getId());
        Appointment appointment = findAppointment(appointmentId);

        if (actor.role() == Role.PATIENT) {
            if (appointment.getPatient().getUser() == null
                    || !appointment.getPatient().getUser().getId().equals(actor.userId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You cannot check in another patient's appointment");
            }
        }

        if (queueEntryRepository.findByAppointmentId(appointment.getId()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_CHECKED_IN", "Appointment is already checked in");
        }

        LocalDate today = LocalDate.now(clock);
        if (!appointment.getAppointmentDate().equals(today)) {
            throw new ApiException(HttpStatus.CONFLICT, "CHECK_IN_DATE_INVALID", "Check-in is only allowed on the appointment date");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (actor.role() == Role.PATIENT && appointment.getStartTime() != null) {
            LocalDateTime earliest = appointment.getAppointmentDate().atTime(appointment.getStartTime()).minusMinutes(60);
            if (now.isBefore(earliest)) {
                throw new ApiException(HttpStatus.CONFLICT, "CHECK_IN_TOO_EARLY", "Self check-in opens 60 minutes before the slot");
            }
        }

        AppointmentStatusTransitions.assertAllowed(appointment.getStatus(), AppointmentStatus.CHECKED_IN);
        AppointmentStatusTransitions.assertAllowed(AppointmentStatus.CHECKED_IN, AppointmentStatus.WAITING);
        appointment.setStatus(AppointmentStatus.WAITING);
        appointment.setUpdatedAt(now);
        appointmentRepository.save(appointment);

        String token = nextToken(doctor, today, now);
        List<QueueEntry> allToday = queueEntryRepository.findByDoctorIdAndQueueDateOrderByQueueSequenceAscIdAsc(doctor.getId(), today);

        QueueEntry entry = new QueueEntry(
                appointment,
                doctor,
                appointment.getPatient(),
                appointment.getClinic(),
                today,
                token,
                0,
                AppointmentStatus.WAITING,
                now,
                now
        );

        int sequence = insertOnlineAndAssignSequences(allToday, entry);
        entry.setQueueSequence(sequence);
        return QueueEntryResponse.from(queueEntryRepository.save(entry));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QueueEntryResponse createWalkIn(WalkInRequest request) {
        Doctor doctor = lockDoctor(request.doctorId());
        if (!doctor.isActive()) {
            throw new ApiException(HttpStatus.CONFLICT, "DOCTOR_INACTIVE", "Doctor is currently inactive");
        }

        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock);
        DoctorAvailability availability = availabilityRepository
                .findByDoctorIdAndDayOfWeek(doctor.getId(), today.getDayOfWeek())
                .orElse(null);
        if (availability == null || !availability.isAvailable()) {
            throw new ApiException(HttpStatus.CONFLICT, "DOCTOR_UNAVAILABLE", "Doctor is not available today");
        }

        Patient patient;
        if (request.patientId() != null) {
            patient = patientRepository.findByIdForUpdate(request.patientId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PATIENT_NOT_FOUND", "Patient not found"));
            boolean hasActiveWithSameDoctor = appointmentRepository
                    .findByPatientIdAndAppointmentDateAndStatusIn(
                            patient.getId(), today, AppointmentStatusTransitions.ACTIVE_STATUSES)
                    .stream()
                    .anyMatch(a -> a.getDoctor().getId().equals(doctor.getId()));
            if (hasActiveWithSameDoctor) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "DUPLICATE_ACTIVE_APPOINTMENT",
                        "Patient already has an active appointment with this doctor today"
                );
            }
        } else {
            if (request.fullName() == null || request.fullName().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "PATIENT_NAME_REQUIRED", "fullName is required for a new walk-in patient");
            }
            patient = patientRepository.save(new Patient(
                    null,
                    request.fullName().trim(),
                    trimOrNull(request.contactNumber()),
                    now
            ));
        }

        Clinic clinic = clinicService.getRequiredClinicEntity();
        Appointment appointment = appointmentRepository.save(new Appointment(
                patient,
                doctor,
                clinic,
                today,
                null,
                null,
                AppointmentStatus.WAITING,
                BookingType.WALK_IN,
                now,
                now
        ));

        String token = nextToken(doctor, today, now);
        List<QueueEntry> allToday = queueEntryRepository.findByDoctorIdAndQueueDateOrderByQueueSequenceAscIdAsc(doctor.getId(), today);
        int nextSequence = allToday.stream().mapToInt(QueueEntry::getQueueSequence).max().orElse(0) + 1;

        QueueEntry entry = new QueueEntry(
                appointment,
                doctor,
                patient,
                clinic,
                today,
                token,
                nextSequence,
                AppointmentStatus.WAITING,
                now,
                now
        );
        return QueueEntryResponse.from(queueEntryRepository.save(entry));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<QueueEntryResponse> reorder(Long doctorId, ReorderRequest request) {
        lockDoctor(doctorId);
        LocalDate today = LocalDate.now(clock);
        List<QueueEntry> allToday = queueEntryRepository.findByDoctorIdAndQueueDateOrderByQueueSequenceAscIdAsc(doctorId, today);
        List<QueueEntry> waiting = allToday.stream()
                .filter(e -> e.getStatus() == AppointmentStatus.WAITING)
                .toList();

        List<Long> requestedIds = request.orderedQueueEntryIds();
        Set<Long> uniqueIds = new HashSet<>(requestedIds);
        if (uniqueIds.size() != requestedIds.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DUPLICATE_QUEUE_ID", "Duplicate queue entry IDs in reorder list");
        }

        Map<Long, QueueEntry> waitingById = new HashMap<>();
        for (QueueEntry e : waiting) {
            waitingById.put(e.getId(), e);
        }
        if (requestedIds.size() != waiting.size() || !waitingById.keySet().equals(uniqueIds)) {
            throw new ApiException(HttpStatus.CONFLICT, "REORDER_MISMATCH", "Reorder list must contain exactly all WAITING entries for this doctor today");
        }

        int baseSeq = allToday.stream()
                .filter(e -> e.getStatus() != AppointmentStatus.WAITING)
                .mapToInt(QueueEntry::getQueueSequence)
                .max()
                .orElse(0);

        int seq = baseSeq + 1;
        for (Long id : requestedIds) {
            QueueEntry entry = waitingById.get(id);
            entry.setQueueSequence(seq++);
            entry.setManuallyReordered(true);
            queueEntryRepository.save(entry);
        }

        return queueEntryRepository.findByDoctorIdAndQueueDateOrderByQueueSequenceAscIdAsc(doctorId, today)
                .stream()
                .map(QueueEntryResponse::from)
                .toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QueueEntryResponse callNext(Long doctorId) {
        lockDoctor(doctorId);
        LocalDate today = LocalDate.now(clock);

        if (queueEntryRepository.existsByDoctorIdAndStatus(doctorId, AppointmentStatus.SERVING)) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_SERVING", "A patient is already being served");
        }

        QueueEntry next = queueEntryRepository
                .findFirstByDoctorIdAndQueueDateAndStatusOrderByQueueSequenceAscIdAsc(doctorId, today, AppointmentStatus.WAITING)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "QUEUE_EMPTY", "No waiting patients in the queue"));

        return moveToServing(next);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QueueEntryResponse startConsultation(Long queueEntryId, AuthenticatedUser actor) {
        QueueEntry existing = findQueueEntry(queueEntryId);
        Doctor doctor = lockDoctor(existing.getDoctor().getId());
        assertDoctorOwner(doctor, actor);

        QueueEntry entry = findQueueEntry(queueEntryId);
        if (queueEntryRepository.existsByDoctorIdAndStatus(doctor.getId(), AppointmentStatus.SERVING)) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_SERVING", "A patient is already being served");
        }

        QueueEntry firstWaiting = queueEntryRepository
                .findFirstByDoctorIdAndQueueDateAndStatusOrderByQueueSequenceAscIdAsc(
                        doctor.getId(),
                        entry.getQueueDate(),
                        AppointmentStatus.WAITING
                )
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "QUEUE_EMPTY", "No waiting patients in the queue"));

        if (!firstWaiting.getId().equals(entry.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_FIRST_IN_QUEUE", "Only the first waiting patient can be started");
        }

        return moveToServing(entry);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QueueEntryResponse completeConsultation(Long queueEntryId, AuthenticatedUser actor) {
        QueueEntry existing = findQueueEntry(queueEntryId);
        Doctor doctor = lockDoctor(existing.getDoctor().getId());
        assertDoctorOwner(doctor, actor);

        QueueEntry entry = findQueueEntry(queueEntryId);
        Appointment appointment = entry.getAppointment();
        AppointmentStatusTransitions.assertAllowed(entry.getStatus(), AppointmentStatus.COMPLETED);
        AppointmentStatusTransitions.assertAllowed(appointment.getStatus(), AppointmentStatus.COMPLETED);

        LocalDateTime now = LocalDateTime.now(clock);
        entry.setStatus(AppointmentStatus.COMPLETED);
        entry.setCompletedTime(now);
        appointment.setStatus(AppointmentStatus.COMPLETED);
        appointment.setUpdatedAt(now);

        LocalDateTime start = entry.getServingStartTime() != null ? entry.getServingStartTime() : entry.getCheckInTime();
        int durationMinutes = (int) Math.max(1, Duration.between(start, now).toMinutes());

        consultationRecordRepository.save(new ConsultationRecord(
                appointment,
                doctor,
                entry.getPatient(),
                start,
                now,
                durationMinutes,
                now
        ));

        appointmentRepository.save(appointment);
        return QueueEntryResponse.from(queueEntryRepository.save(entry));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QueueEntryResponse markQueueNoShow(Long queueEntryId) {
        QueueEntry existing = findQueueEntry(queueEntryId);
        lockDoctor(existing.getDoctor().getId());
        QueueEntry entry = findQueueEntry(queueEntryId);
        Appointment appointment = entry.getAppointment();

        AppointmentStatusTransitions.assertAllowed(entry.getStatus(), AppointmentStatus.NO_SHOW);
        AppointmentStatusTransitions.assertAllowed(appointment.getStatus(), AppointmentStatus.NO_SHOW);

        LocalDateTime now = LocalDateTime.now(clock);
        entry.setStatus(AppointmentStatus.NO_SHOW);
        appointment.setStatus(AppointmentStatus.NO_SHOW);
        appointment.setUpdatedAt(now);
        appointmentRepository.save(appointment);
        return QueueEntryResponse.from(queueEntryRepository.save(entry));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AppointmentResponse markAppointmentNoShow(Long appointmentId) {
        Appointment existing = findAppointment(appointmentId);
        lockDoctor(existing.getDoctor().getId());
        Appointment appointment = findAppointment(appointmentId);

        AppointmentStatusTransitions.assertAllowed(appointment.getStatus(), AppointmentStatus.NO_SHOW);

        LocalDateTime now = LocalDateTime.now(clock);
        if (appointment.getStatus() == AppointmentStatus.BOOKED && appointment.getStartTime() != null) {
            LocalDateTime graceEnd = appointment.getAppointmentDate().atTime(appointment.getStartTime()).plusMinutes(15);
            if (now.isBefore(graceEnd)) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "NO_SHOW_TOO_EARLY",
                        "BOOKED appointment can only be marked NO_SHOW 15 minutes or more after slot start"
                );
            }
        }

        appointment.setStatus(AppointmentStatus.NO_SHOW);
        appointment.setUpdatedAt(now);

        QueueEntry entry = queueEntryRepository.findByAppointmentId(appointment.getId()).orElse(null);
        if (entry != null) {
            AppointmentStatusTransitions.assertAllowed(entry.getStatus(), AppointmentStatus.NO_SHOW);
            entry.setStatus(AppointmentStatus.NO_SHOW);
            queueEntryRepository.save(entry);
        }

        return AppointmentResponse.from(appointmentRepository.save(appointment));
    }

    @Transactional(readOnly = true)
    public List<QueueEntryResponse> getDoctorQueue(Long doctorId, LocalDate date, AuthenticatedUser actor) {
        Doctor doctor = doctorRepository.findById(doctorId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCTOR_NOT_FOUND", "Doctor not found"));
        if (actor.role() == Role.DOCTOR && !doctor.getUser().getId().equals(actor.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Doctors may only view their own queue");
        }
        LocalDate target = date != null ? date : LocalDate.now(clock);
        return queueEntryRepository.findByDoctorIdAndQueueDateOrderByQueueSequenceAscIdAsc(doctorId, target)
                .stream()
                .map(QueueEntryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MyQueueStatusResponse> getMyStatus(AuthenticatedUser actor) {
        Patient patient = patientRepository.findByUserId(actor.userId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PATIENT_NOT_FOUND", "Patient profile not found"));
        LocalDate today = LocalDate.now(clock);
        List<QueueEntry> mine = queueEntryRepository.findByPatientIdAndQueueDateOrderByCheckInTimeDesc(patient.getId(), today);

        List<MyQueueStatusResponse> result = new ArrayList<>();
        for (QueueEntry entry : mine) {
            int position = 0;
            int ahead = 0;
            if (entry.getStatus() == AppointmentStatus.WAITING) {
                List<QueueEntry> waiting = queueEntryRepository
                        .findByDoctorIdAndQueueDateAndStatusOrderByQueueSequenceAscIdAsc(
                                entry.getDoctor().getId(), today, AppointmentStatus.WAITING);
                for (int i = 0; i < waiting.size(); i++) {
                    if (waiting.get(i).getId().equals(entry.getId())) {
                        ahead = i;
                        position = i + 1;
                        break;
                    }
                }
            }
            WaitingTimeResponse wt = waitingTimeService.calculateForEntry(entry);
            result.add(new MyQueueStatusResponse(
                    entry.getId(),
                    entry.getAppointment().getId(),
                    entry.getDoctor().getId(),
                    entry.getDoctor().getUser().getName(),
                    entry.getDoctor().getSpecialization(),
                    entry.getQueueDate(),
                    entry.getTokenNumber(),
                    entry.getStatus(),
                    position,
                    ahead,
                    wt.estimatedMinutes(),
                    wt.displayMessage(),
                    entry.getCheckInTime(),
                    entry.getServingStartTime(),
                    entry.getCompletedTime()
            ));
        }
        return result;
    }

    private QueueEntryResponse moveToServing(QueueEntry entry) {
        Appointment appointment = entry.getAppointment();
        AppointmentStatusTransitions.assertAllowed(entry.getStatus(), AppointmentStatus.SERVING);
        AppointmentStatusTransitions.assertAllowed(appointment.getStatus(), AppointmentStatus.SERVING);

        LocalDateTime now = LocalDateTime.now(clock);
        entry.setStatus(AppointmentStatus.SERVING);
        entry.setServingStartTime(now);
        appointment.setStatus(AppointmentStatus.SERVING);
        appointment.setUpdatedAt(now);
        appointmentRepository.save(appointment);
        return QueueEntryResponse.from(queueEntryRepository.save(entry));
    }

    private int insertOnlineAndAssignSequences(List<QueueEntry> allToday, QueueEntry incoming) {
        List<QueueEntry> waiting = new ArrayList<>(allToday.stream()
                .filter(e -> e.getStatus() == AppointmentStatus.WAITING)
                .toList());

        LocalTime incomingSlot = incoming.getAppointment().getStartTime();
        int insertIndex = findOnlineInsertIndex(waiting, incomingSlot);
        waiting.add(insertIndex, incoming);

        int baseSeq = allToday.stream()
                .filter(e -> e.getStatus() != AppointmentStatus.WAITING)
                .mapToInt(QueueEntry::getQueueSequence)
                .max()
                .orElse(0);

        int assignedForIncoming = baseSeq + insertIndex + 1;
        for (int i = 0; i < waiting.size(); i++) {
            QueueEntry e = waiting.get(i);
            int targetSeq = baseSeq + i + 1;
            if (e != incoming && e.getQueueSequence() != targetSeq) {
                e.setQueueSequence(targetSeq);
                queueEntryRepository.save(e);
            }
        }
        return assignedForIncoming;
    }

    private int findOnlineInsertIndex(List<QueueEntry> waiting, LocalTime incomingSlot) {
        for (int i = 0; i < waiting.size(); i++) {
            QueueEntry e = waiting.get(i);
            if (!e.isManuallyReordered()) {
                boolean isWalkIn = e.getAppointment().getBookingType() == BookingType.WALK_IN;
                LocalTime otherSlot = e.getAppointment().getStartTime();
                boolean hasLaterSlot = incomingSlot != null && otherSlot != null && otherSlot.isAfter(incomingSlot);
                if (isWalkIn || hasLaterSlot) {
                    return i;
                }
            }
        }
        return waiting.size();
    }

    private String nextToken(Doctor doctor, LocalDate queueDate, LocalDateTime now) {
        TokenCounterId id = new TokenCounterId(doctor.getId(), queueDate);
        TokenCounter counter = tokenCounterRepository.findById(id)
                .orElseGet(() -> new TokenCounter(id, doctor, 0, now));
        int next = counter.getLastNumber() + 1;
        counter.setLastNumber(next);
        tokenCounterRepository.save(counter);
        return String.format("Q%03d", next);
    }

    private Doctor lockDoctor(Long doctorId) {
        return doctorRepository.findByIdForUpdate(doctorId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCTOR_NOT_FOUND", "Doctor not found"));
    }

    private Appointment findAppointment(Long id) {
        return appointmentRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "APPOINTMENT_NOT_FOUND", "Appointment not found"));
    }

    private QueueEntry findQueueEntry(Long id) {
        return queueEntryRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEUE_ENTRY_NOT_FOUND", "Queue entry not found"));
    }

    private void assertDoctorOwner(Doctor doctor, AuthenticatedUser actor) {
        if (!doctor.getUser().getId().equals(actor.userId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Doctors may only manage their own queue");
        }
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
