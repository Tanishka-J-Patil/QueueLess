package com.queueless.controller;

import com.queueless.dto.ClinicDto;
import com.queueless.dto.ClinicDto.ClinicUpdateRequest;
import com.queueless.service.ClinicService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/clinic")
@PreAuthorize("hasRole('ADMIN')")
public class ClinicController {

    private final ClinicService clinicService;

    public ClinicController(ClinicService clinicService) {
        this.clinicService = clinicService;
    }

    @GetMapping
    public ResponseEntity<ClinicDto> getClinic() {
        return ResponseEntity.ok(clinicService.getClinic());
    }

    @PutMapping
    public ResponseEntity<ClinicDto> updateClinic(@Valid @RequestBody ClinicUpdateRequest request) {
        return ResponseEntity.ok(clinicService.updateClinic(request));
    }
}
