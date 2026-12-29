package com.queueless.controller;

import com.queueless.dto.AdminDtos.CreateReceptionistRequest;
import com.queueless.dto.AdminDtos.DailyReportResponse;
import com.queueless.dto.AdminDtos.DashboardResponse;
import com.queueless.dto.AdminDtos.UserActiveRequest;
import com.queueless.dto.DoctorResponse;
import com.queueless.dto.UserResponse;
import com.queueless.security.AuthenticatedUser;
import com.queueless.service.AdminService;
import com.queueless.service.DoctorService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;
    private final DoctorService doctorService;

    public AdminController(AdminService adminService, DoctorService doctorService) {
        this.adminService = adminService;
        this.doctorService = doctorService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardResponse> dashboard() {
        return ResponseEntity.ok(adminService.getDashboard());
    }

    @GetMapping("/doctors")
    public ResponseEntity<List<DoctorResponse>> doctors() {
        return ResponseEntity.ok(doctorService.listAllDoctors());
    }

    @GetMapping("/reports/daily")
    public ResponseEntity<DailyReportResponse> dailyReport(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return ResponseEntity.ok(adminService.getDailyReport(date));
    }

    @PostMapping("/receptionists")
    public ResponseEntity<UserResponse> createReceptionist(@Valid @RequestBody CreateReceptionistRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createReceptionist(request));
    }

    @GetMapping("/users")
    public ResponseEntity<Page<UserResponse>> users(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(adminService.listUsers(pageable));
    }

    @PatchMapping("/users/{id}/active")
    public ResponseEntity<UserResponse> setUserActive(
            @PathVariable Long id,
            @Valid @RequestBody UserActiveRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(adminService.setUserActive(id, request.active(), actor));
    }
}
