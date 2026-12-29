package com.queueless.service;

import com.queueless.dto.ClinicDto;
import com.queueless.dto.ClinicDto.ClinicUpdateRequest;
import com.queueless.entity.Clinic;
import com.queueless.exception.ApiException;
import com.queueless.repository.ClinicRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClinicService {

    private final ClinicRepository clinicRepository;
    private final Clock clock;

    public ClinicService(ClinicRepository clinicRepository, Clock clock) {
        this.clinicRepository = clinicRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Clinic getRequiredClinicEntity() {
        return clinicRepository.findAll().stream()
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CLINIC_NOT_FOUND", "Clinic settings have not been configured"));
    }

    @Transactional(readOnly = true)
    public ClinicDto getClinic() {
        return ClinicDto.from(getRequiredClinicEntity());
    }

    @Transactional
    public ClinicDto updateClinic(ClinicUpdateRequest request) {
        if (!request.openingTime().isBefore(request.closingTime())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_HOURS", "Opening time must be before closing time");
        }
        Clinic clinic = clinicRepository.findAll().stream().findFirst().orElse(null);
        if (clinic == null) {
            clinic = new Clinic(
                    request.name().trim(),
                    request.address().trim(),
                    trimOrNull(request.contactNumber()),
                    request.openingTime(),
                    request.closingTime(),
                    request.slotMinutes(),
                    LocalDateTime.now(clock)
            );
        } else {
            clinic.setName(request.name().trim());
            clinic.setAddress(request.address().trim());
            clinic.setContactNumber(trimOrNull(request.contactNumber()));
            clinic.setOpeningTime(request.openingTime());
            clinic.setClosingTime(request.closingTime());
            clinic.setSlotMinutes(request.slotMinutes());
        }
        return ClinicDto.from(clinicRepository.save(clinic));
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
