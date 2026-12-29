package com.queueless.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record ErrorResponse(
        OffsetDateTime timestamp,
        int status,
        String code,
        String message,
        List<FieldErrorItem> fieldErrors,
        String path
) {
    public record FieldErrorItem(String field, String message) {
    }
}
