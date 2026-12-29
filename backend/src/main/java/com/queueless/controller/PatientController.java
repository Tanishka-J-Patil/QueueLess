package com.queueless.controller;

import com.queueless.dto.QueueDtos.PatientSummaryResponse;
import com.queueless.repository.PatientRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/patients")
@PreAuthorize("hasAnyRole('RECEPTIONIST', 'ADMIN')")
public class PatientController {

    private final PatientRepository patientRepository;

    public PatientController(PatientRepository patientRepository) {
        this.patientRepository = patientRepository;
    }

    @GetMapping
    public ResponseEntity<Page<PatientSummaryResponse>> search(
            @RequestParam(defaultValue = "") String search,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(patientRepository.search(search.trim(), pageable).map(PatientSummaryResponse::from));
    }
}
