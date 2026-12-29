package com.queueless.dto;

import com.queueless.enums.AppointmentStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Map;

public final class AdminDtos {

    private AdminDtos() {
    }

    public record CreateReceptionistRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 160) String email,
            @NotBlank @Size(min = 8, max = 100) String password
    ) {
    }

    public record UserActiveRequest(
            @NotNull Boolean active
    ) {
    }

    public record DashboardResponse(
            long totalDoctors,
            long activeDoctors,
            long totalReceptionists,
            long totalPatients,
            Map<AppointmentStatus, Long> todayStatusCounts,
            Double averageWaitMinutesToday
    ) {
    }

    public record DailyReportResponse(
            LocalDate date,
            long totalAppointments,
            long onlineAppointments,
            long walkInAppointments,
            Map<AppointmentStatus, Long> statusCounts,
            Double averageWaitMinutes,
            Double averageConsultationMinutes
    ) {
    }
}
