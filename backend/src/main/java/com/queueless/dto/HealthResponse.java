package com.queueless.dto;

import java.time.OffsetDateTime;

public record HealthResponse(
        String status,
        String service,
        OffsetDateTime timestamp,
        DatabaseHealth database
) {
    public record DatabaseHealth(String status) {
    }
}
