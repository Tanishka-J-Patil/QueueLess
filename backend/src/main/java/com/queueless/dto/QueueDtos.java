package com.queueless.dto;

import com.queueless.entity.Patient;
import com.queueless.entity.QueueEntry;
import com.queueless.enums.AppointmentStatus;
import com.queueless.enums.BookingType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class QueueDtos {

    private QueueDtos() {
    }

    public record QueueEntryResponse(
            Long id,
            Long appointmentId,
            Long doctorId,
            String doctorName,
            Long patientId,
            String patientName,
            LocalDate queueDate,
            String tokenNumber,
            int queueSequence,
            AppointmentStatus status,
            BookingType bookingType,
            LocalTime slotTime,
            LocalDateTime checkInTime,
            LocalDateTime servingStartTime,
            LocalDateTime completedTime,
            boolean manuallyReordered
    ) {
        public static QueueEntryResponse from(QueueEntry e) {
            return new QueueEntryResponse(
                    e.getId(),
                    e.getAppointment().getId(),
                    e.getDoctor().getId(),
                    e.getDoctor().getUser().getName(),
                    e.getPatient().getId(),
                    e.getPatient().getFullName(),
                    e.getQueueDate(),
                    e.getTokenNumber(),
                    e.getQueueSequence(),
                    e.getStatus(),
                    e.getAppointment().getBookingType(),
                    e.getAppointment().getStartTime(),
                    e.getCheckInTime(),
                    e.getServingStartTime(),
                    e.getCompletedTime(),
                    e.isManuallyReordered()
            );
        }
    }

    public record MyQueueStatusResponse(
            Long queueEntryId,
            Long appointmentId,
            Long doctorId,
            String doctorName,
            String doctorSpecialization,
            LocalDate queueDate,
            String tokenNumber,
            AppointmentStatus status,
            int position,
            int patientsAhead,
            Integer estimatedMinutes,
            String waitMessage,
            LocalDateTime checkInTime,
            LocalDateTime servingStartTime,
            LocalDateTime completedTime
    ) {
    }

    public record WalkInRequest(
            @NotNull Long doctorId,
            Long patientId,
            @Size(max = 120) String fullName,
            @Size(max = 30) String contactNumber
    ) {
    }

    public record ReorderRequest(
            @NotEmpty List<@NotNull Long> orderedQueueEntryIds
    ) {
    }

    public record PatientSummaryResponse(
            Long id,
            String fullName,
            String contactNumber,
            boolean registered
    ) {
        public static PatientSummaryResponse from(Patient p) {
            return new PatientSummaryResponse(
                    p.getId(),
                    p.getFullName(),
                    p.getContactNumber(),
                    p.getUser() != null
            );
        }
    }

    public record ConsultationRecordResponse(
            Long id,
            Long appointmentId,
            Long doctorId,
            Long patientId,
            LocalDateTime startTime,
            LocalDateTime endTime,
            int durationMinutes
    ) {
    }
}
