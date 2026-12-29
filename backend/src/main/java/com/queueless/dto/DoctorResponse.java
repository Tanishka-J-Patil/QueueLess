package com.queueless.dto;

import com.queueless.entity.Doctor;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

public record DoctorResponse(
        Long id,
        Long userId,
        String name,
        String email,
        String specialization,
        String contactNumber,
        int defaultConsultationMinutes,
        boolean active
) {
    public static DoctorResponse from(Doctor doctor) {
        return new DoctorResponse(
                doctor.getId(),
                doctor.getUser().getId(),
                doctor.getUser().getName(),
                doctor.getUser().getEmail(),
                doctor.getSpecialization(),
                doctor.getContactNumber(),
                doctor.getDefaultConsultationMinutes(),
                doctor.isActive()
        );
    }

    public record CreateDoctorRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 160) String email,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank @Size(max = 120) String specialization,
            @Size(max = 30) String contactNumber,
            @Min(5) @Max(120) int defaultConsultationMinutes
    ) {
    }

    public record UpdateDoctorRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 120) String specialization,
            @Size(max = 30) String contactNumber,
            @Min(5) @Max(120) int defaultConsultationMinutes
    ) {
    }

    public record ActiveRequest(
            @NotNull Boolean active
    ) {
    }

    public record AvailabilityItem(
            @NotNull DayOfWeek dayOfWeek,
            @NotNull LocalTime startTime,
            @NotNull LocalTime endTime,
            boolean available
    ) {
    }

    public record UpdateAvailabilityRequest(
            @NotNull List<@jakarta.validation.Valid AvailabilityItem> items
    ) {
    }

    public record SlotResponse(
            LocalTime startTime,
            LocalTime endTime,
            boolean available
    ) {
    }
}
