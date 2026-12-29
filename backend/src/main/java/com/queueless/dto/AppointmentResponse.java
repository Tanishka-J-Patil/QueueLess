package com.queueless.dto;

import com.queueless.entity.Appointment;
import com.queueless.enums.AppointmentStatus;
import com.queueless.enums.BookingType;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public record AppointmentResponse(
        Long id,
        Long patientId,
        String patientName,
        Long doctorId,
        String doctorName,
        String doctorSpecialization,
        LocalDate appointmentDate,
        LocalTime startTime,
        LocalTime endTime,
        AppointmentStatus status,
        BookingType bookingType,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static AppointmentResponse from(Appointment a) {
        return new AppointmentResponse(
                a.getId(),
                a.getPatient().getId(),
                a.getPatient().getFullName(),
                a.getDoctor().getId(),
                a.getDoctor().getUser().getName(),
                a.getDoctor().getSpecialization(),
                a.getAppointmentDate(),
                a.getStartTime(),
                a.getEndTime(),
                a.getStatus(),
                a.getBookingType(),
                a.getCreatedAt(),
                a.getUpdatedAt()
        );
    }

    public record CreateAppointmentRequest(
            @NotNull Long doctorId,
            Long patientId,
            @NotNull LocalDate appointmentDate,
            @NotNull LocalTime startTime
    ) {
    }

    public record RescheduleRequest(
            @NotNull LocalDate appointmentDate,
            @NotNull LocalTime startTime
    ) {
    }
}
