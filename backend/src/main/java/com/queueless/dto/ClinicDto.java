package com.queueless.dto;

import com.queueless.entity.Clinic;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;

public record ClinicDto(
        Long id,
        String name,
        String address,
        String contactNumber,
        LocalTime openingTime,
        LocalTime closingTime,
        int slotMinutes
) {
    public static ClinicDto from(Clinic clinic) {
        return new ClinicDto(
                clinic.getId(),
                clinic.getName(),
                clinic.getAddress(),
                clinic.getContactNumber(),
                clinic.getOpeningTime(),
                clinic.getClosingTime(),
                clinic.getSlotMinutes()
        );
    }

    public record ClinicUpdateRequest(
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 255) String address,
            @Size(max = 30) String contactNumber,
            @NotNull LocalTime openingTime,
            @NotNull LocalTime closingTime,
            @Min(5) @Max(120) int slotMinutes
    ) {
    }
}
