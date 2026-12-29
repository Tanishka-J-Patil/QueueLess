package com.queueless.service;

import com.queueless.dto.WaitingTimeResponse;
import com.queueless.entity.ConsultationRecord;
import com.queueless.entity.Doctor;
import com.queueless.entity.DoctorAvailability;
import com.queueless.entity.QueueEntry;
import com.queueless.enums.AppointmentStatus;
import com.queueless.enums.Role;
import com.queueless.exception.ApiException;
import com.queueless.repository.ConsultationRecordRepository;
import com.queueless.repository.DoctorAvailabilityRepository;
import com.queueless.repository.QueueEntryRepository;
import com.queueless.security.AuthenticatedUser;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WaitingTimeService {

    private final QueueEntryRepository queueEntryRepository;
    private final ConsultationRecordRepository consultationRecordRepository;
    private final DoctorAvailabilityRepository availabilityRepository;
    private final Clock clock;

    public WaitingTimeService(
            QueueEntryRepository queueEntryRepository,
            ConsultationRecordRepository consultationRecordRepository,
            DoctorAvailabilityRepository availabilityRepository,
            Clock clock
    ) {
        this.queueEntryRepository = queueEntryRepository;
        this.consultationRecordRepository = consultationRecordRepository;
        this.availabilityRepository = availabilityRepository;
        this.clock = clock;
    }

    public double computeAverageMinutes(List<Integer> recentDurations, int defaultMinutes) {
        if (recentDurations == null || recentDurations.size() < 5) {
            return defaultMinutes;
        }
        return recentDurations.stream()
                .mapToInt(Integer::intValue)
                .average()
                .orElse(defaultMinutes);
    }

    public int computeEstimateMinutes(double avgMinutes, LocalDateTime servingStartTime, int waitingAhead, LocalDateTime now) {
        double remaining = 0.0;
        if (servingStartTime != null) {
            double elapsed = Math.max(0.0, Duration.between(servingStartTime, now).toSeconds() / 60.0);
            remaining = Math.max(avgMinutes - elapsed, 2.0);
        }
        double total = remaining + (Math.max(0, waitingAhead) * avgMinutes);
        return (int) Math.round(total);
    }

    @Transactional(readOnly = true)
    public WaitingTimeResponse getWaitingTime(Long queueEntryId, AuthenticatedUser actor) {
        QueueEntry entry = queueEntryRepository.findById(queueEntryId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEUE_ENTRY_NOT_FOUND", "Queue entry not found"));
        assertCanView(entry, actor);
        return calculateForEntry(entry);
    }

    @Transactional(readOnly = true)
    public WaitingTimeResponse calculateForEntry(QueueEntry entry) {
        Doctor doctor = entry.getDoctor();
        LocalDateTime now = LocalDateTime.now(clock);

        if (!doctor.isActive()) {
            return new WaitingTimeResponse(
                    entry.getId(), entry.getTokenNumber(), entry.getStatus(),
                    false, null, "Doctor is currently inactive", 0, doctor.getDefaultConsultationMinutes()
            );
        }

        DoctorAvailability availability = availabilityRepository
                .findByDoctorIdAndDayOfWeek(doctor.getId(), entry.getQueueDate().getDayOfWeek())
                .orElse(null);
        if (availability == null || !availability.isAvailable()) {
            return new WaitingTimeResponse(
                    entry.getId(), entry.getTokenNumber(), entry.getStatus(),
                    false, null, "Doctor is unavailable on this day", 0, doctor.getDefaultConsultationMinutes()
            );
        }

        if (entry.getStatus() == AppointmentStatus.SERVING) {
            double avg = loadAverageMinutes(doctor);
            return new WaitingTimeResponse(
                    entry.getId(), entry.getTokenNumber(), entry.getStatus(),
                    true, 0, "Currently being served", 0, avg
            );
        }

        if (entry.getStatus() != AppointmentStatus.WAITING) {
            return new WaitingTimeResponse(
                    entry.getId(), entry.getTokenNumber(), entry.getStatus(),
                    false, null, "Not waiting in queue (" + entry.getStatus() + ")", 0, doctor.getDefaultConsultationMinutes()
            );
        }

        double avg = loadAverageMinutes(doctor);
        List<QueueEntry> waiting = queueEntryRepository
                .findByDoctorIdAndQueueDateAndStatusOrderByQueueSequenceAscIdAsc(
                        doctor.getId(), entry.getQueueDate(), AppointmentStatus.WAITING);

        int ahead = 0;
        for (QueueEntry w : waiting) {
            if (w.getId().equals(entry.getId())) {
                break;
            }
            ahead++;
        }

        QueueEntry serving = queueEntryRepository
                .findFirstByDoctorIdAndQueueDateAndStatus(doctor.getId(), entry.getQueueDate(), AppointmentStatus.SERVING)
                .orElse(null);
        LocalDateTime servingStart = serving != null ? serving.getServingStartTime() : null;

        int estimate = computeEstimateMinutes(avg, servingStart, ahead, now);
        String message = "about " + estimate + " min";
        return new WaitingTimeResponse(
                entry.getId(), entry.getTokenNumber(), entry.getStatus(),
                true, estimate, message, ahead, avg
        );
    }

    private double loadAverageMinutes(Doctor doctor) {
        List<Integer> durations = consultationRecordRepository
                .findByDoctorIdOrderByEndTimeDescIdDesc(doctor.getId(), PageRequest.of(0, 20))
                .stream()
                .map(ConsultationRecord::getDurationMinutes)
                .toList();
        return computeAverageMinutes(durations, doctor.getDefaultConsultationMinutes());
    }

    private void assertCanView(QueueEntry entry, AuthenticatedUser actor) {
        switch (actor.role()) {
            case ADMIN, RECEPTIONIST -> { }
            case DOCTOR -> {
                if (!entry.getDoctor().getUser().getId().equals(actor.userId())) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Doctors may only view their own queue estimates");
                }
            }
            case PATIENT -> {
                if (entry.getPatient().getUser() == null
                        || !entry.getPatient().getUser().getId().equals(actor.userId())) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You cannot view another patient's waiting time");
                }
            }
        }
    }
}
