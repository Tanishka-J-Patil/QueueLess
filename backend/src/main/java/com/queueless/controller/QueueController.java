package com.queueless.controller;

import com.queueless.dto.QueueDtos.MyQueueStatusResponse;
import com.queueless.dto.QueueDtos.QueueEntryResponse;
import com.queueless.dto.QueueDtos.ReorderRequest;
import com.queueless.dto.QueueDtos.WalkInRequest;
import com.queueless.dto.WaitingTimeResponse;
import com.queueless.security.AuthenticatedUser;
import com.queueless.service.QueueService;
import com.queueless.service.WaitingTimeService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/queue")
public class QueueController {

    private final QueueService queueService;
    private final WaitingTimeService waitingTimeService;

    public QueueController(QueueService queueService, WaitingTimeService waitingTimeService) {
        this.queueService = queueService;
        this.waitingTimeService = waitingTimeService;
    }

    @PostMapping("/check-in/{appointmentId}")
    @PreAuthorize("hasAnyRole('PATIENT', 'RECEPTIONIST')")
    public ResponseEntity<QueueEntryResponse> checkIn(
            @PathVariable Long appointmentId,
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(queueService.checkIn(appointmentId, actor));
    }

    @PostMapping("/walk-in")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    public ResponseEntity<QueueEntryResponse> walkIn(@Valid @RequestBody WalkInRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(queueService.createWalkIn(request));
    }

    @GetMapping("/doctor/{doctorId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST', 'DOCTOR')")
    public ResponseEntity<List<QueueEntryResponse>> getDoctorQueue(
            @PathVariable Long doctorId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(queueService.getDoctorQueue(doctorId, date, actor));
    }

    @GetMapping("/my-status")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<List<MyQueueStatusResponse>> getMyStatus(
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(queueService.getMyStatus(actor));
    }

    @PostMapping("/doctor/{doctorId}/call-next")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    public ResponseEntity<QueueEntryResponse> callNext(@PathVariable Long doctorId) {
        return ResponseEntity.ok(queueService.callNext(doctorId));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<QueueEntryResponse> start(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(queueService.startConsultation(id, actor));
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<QueueEntryResponse> complete(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(queueService.completeConsultation(id, actor));
    }

    @PostMapping("/{id}/no-show")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    public ResponseEntity<QueueEntryResponse> markNoShow(@PathVariable Long id) {
        return ResponseEntity.ok(queueService.markQueueNoShow(id));
    }

    @PutMapping("/doctor/{doctorId}/order")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    public ResponseEntity<List<QueueEntryResponse>> reorder(
            @PathVariable Long doctorId,
            @Valid @RequestBody ReorderRequest request
    ) {
        return ResponseEntity.ok(queueService.reorder(doctorId, request));
    }

    @GetMapping("/{id}/waiting-time")
    public ResponseEntity<WaitingTimeResponse> waitingTime(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(waitingTimeService.getWaitingTime(id, actor));
    }
}
