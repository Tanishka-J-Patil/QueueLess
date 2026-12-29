package com.queueless.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.queueless.dto.AuthResponse;
import com.queueless.dto.LoginRequest;
import com.queueless.dto.RegisterRequest;
import com.queueless.entity.Patient;
import com.queueless.entity.User;
import com.queueless.enums.Role;
import com.queueless.exception.ApiException;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.PatientRepository;
import com.queueless.repository.UserRepository;
import com.queueless.security.JwtService;
import com.queueless.service.AuthService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-29T03:00:00Z"), ZoneId.of("Asia/Kolkata"));
    private UserRepository userRepository;
    private PatientRepository patientRepository;
    private DoctorRepository doctorRepository;
    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        patientRepository = mock(PatientRepository.class);
        doctorRepository = mock(DoctorRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService("unit-test-secret-key-at-least-32-bytes-long", 60, FIXED_CLOCK);
        authService = new AuthService(userRepository, patientRepository, doctorRepository, passwordEncoder, jwtService, FIXED_CLOCK);
    }

    @Test
    void registerCreatesHashedPatientAndProfile() {
        when(userRepository.existsByEmailIgnoreCase("asha@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(patientRepository.save(any(Patient.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse response = authService.register(new RegisterRequest("Asha", "Asha@Example.com", "secret123", "9876543210"));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User saved = userCaptor.getValue();
        assertEquals(Role.PATIENT, saved.getRole());
        assertEquals("asha@example.com", saved.getEmail());
        assertNotEquals("secret123", saved.getPasswordHash());
        assertTrue(passwordEncoder.matches("secret123", saved.getPasswordHash()));
        verify(patientRepository).save(any(Patient.class));
        assertEquals(Role.PATIENT, response.user().role());
        assertEquals("Bearer", response.tokenType());
    }

    @Test
    void registerRejectsDuplicateEmailWith409() {
        when(userRepository.existsByEmailIgnoreCase("asha@example.com")).thenReturn(true);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> authService.register(new RegisterRequest("Asha", "asha@example.com", "secret123", null))
        );
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void loginSucceedsForAllRoles(Role role) {
        String email = role.name().toLowerCase() + "@example.com";
        User user = new User(role.name(), email, passwordEncoder.encode("secret123"), role, true, LocalDateTime.now(FIXED_CLOCK));
        when(userRepository.findByEmailIgnoreCase(email)).thenReturn(Optional.of(user));

        AuthResponse response = authService.login(new LoginRequest(email, "secret123"));
        assertEquals(role, response.user().role());
        assertEquals(role.name(), jwtService.parseClaims(response.token()).get("role", String.class));
    }

    @Test
    void loginRejectsWrongPasswordWith401() {
        User user = new User("Asha", "asha@example.com", passwordEncoder.encode("secret123"), Role.PATIENT, true, LocalDateTime.now(FIXED_CLOCK));
        when(userRepository.findByEmailIgnoreCase("asha@example.com")).thenReturn(Optional.of(user));

        ApiException ex = assertThrows(ApiException.class, () -> authService.login(new LoginRequest("asha@example.com", "wrong")));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }

    @Test
    void loginRejectsDeactivatedUserWith401() {
        User user = new User("Asha", "asha@example.com", passwordEncoder.encode("secret123"), Role.PATIENT, false, LocalDateTime.now(FIXED_CLOCK));
        when(userRepository.findByEmailIgnoreCase("asha@example.com")).thenReturn(Optional.of(user));

        ApiException ex = assertThrows(ApiException.class, () -> authService.login(new LoginRequest("asha@example.com", "secret123")));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatus());
    }
}
