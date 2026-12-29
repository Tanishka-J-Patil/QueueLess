package com.queueless.service;

import com.queueless.dto.AuthResponse;
import com.queueless.dto.LoginRequest;
import com.queueless.dto.RegisterRequest;
import com.queueless.dto.UserResponse;
import com.queueless.entity.Patient;
import com.queueless.entity.User;
import com.queueless.enums.Role;
import com.queueless.exception.ApiException;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.PatientRepository;
import com.queueless.repository.UserRepository;
import com.queueless.security.JwtService;
import com.queueless.security.JwtService.IssuedToken;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Clock clock;

    public AuthService(
            UserRepository userRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.clock = clock;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "An account with this email already exists");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        User user = new User(
                request.name().trim(),
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                Role.PATIENT,
                true,
                now
        );
        user = userRepository.save(user);

        String contact = request.contactNumber() == null || request.contactNumber().isBlank()
                ? null
                : request.contactNumber().trim();
        Patient patient = new Patient(user, user.getName(), contact, now);
        patient = patientRepository.save(patient);

        IssuedToken issued = jwtService.generateToken(user);
        return new AuthResponse(issued.token(), "Bearer", issued.expiresAt(), UserResponse.from(user, null, patient.getId()));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password"));

        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password");
        }

        IssuedToken issued = jwtService.generateToken(user);
        return new AuthResponse(issued.token(), "Bearer", issued.expiresAt(), toUserResponse(user));
    }

    @Transactional(readOnly = true)
    public UserResponse me(Long userId) {
        User user = userRepository.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "User is not active"));
        return toUserResponse(user);
    }

    private UserResponse toUserResponse(User user) {
        Long doctorId = doctorRepository.findByUserId(user.getId()).map(d -> d.getId()).orElse(null);
        Long patientId = patientRepository.findByUserId(user.getId()).map(Patient::getId).orElse(null);
        return UserResponse.from(user, doctorId, patientId);
    }
}
