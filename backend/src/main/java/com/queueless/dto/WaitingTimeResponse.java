package com.queueless.dto;

import com.queueless.enums.AppointmentStatus;

public record WaitingTimeResponse(
        Long queueEntryId,
        String tokenNumber,
        AppointmentStatus status,
        boolean available,
        Integer estimatedMinutes,
        String displayMessage,
        int patientsAhead,
        double averageConsultationMinutes
) {
}
