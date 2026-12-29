package com.queueless.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.queueless.dto.WaitingTimeResponse;
import com.queueless.entity.Appointment;
import com.queueless.entity.Clinic;
import com.queueless.entity.ConsultationRecord;
import com.queueless.entity.Doctor;
import com.queueless.entity.DoctorAvailability;
import com.queueless.entity.Patient;
import com.queueless.entity.QueueEntry;
import com.queueless.entity.User;
import com.queueless.enums.AppointmentStatus;
import com.queueless.enums.BookingType;
import com.queueless.enums.Role;
import com.queueless.exception.ApiException;
import com.queueless.repository.ConsultationRecordRepository;
import com.queueless.repository.DoctorAvailabilityRepository;
import com.queueless.repository.QueueEntryRepository;
import com.queueless.security.AuthenticatedUser;
import com.queueless.service.WaitingTimeService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

class WaitingTimeServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T04:30:00Z"), ZoneId.of("Asia/Kolkata"));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    private QueueEntryRepository queueEntryRepository;
    private ConsultationRecordRepository recordRepository;
    private DoctorAvailabilityRepository availabilityRepository;
    private WaitingTimeService service;

    private Clinic clinic;
    private Doctor doctor;
    private Patient p1;
    private Patient p2;
    private Patient p3;
    private Patient pServing;

    @BeforeEach
    void setUp() {
        queueEntryRepository = mock(QueueEntryRepository.class);
        recordRepository = mock(ConsultationRecordRepository.class);
        availabilityRepository = mock(DoctorAvailabilityRepository.class);
        service = new WaitingTimeService(queueEntryRepository, recordRepository, availabilityRepository, CLOCK);

        clinic = new Clinic("Clinic", "1 Main", "999", LocalTime.of(9, 0), LocalTime.of(17, 0), 15, NOW);
        User du = new User("Dr. A", "a@test.com", "hash", Role.DOCTOR, true, NOW);
        ReflectionTestUtils.setField(du, "id", 1L);
        doctor = new Doctor(du, "General", "900", 12, true, NOW);
        ReflectionTestUtils.setField(doctor, "id", 10L);

        pServing = patient(100L, 1000L, "Serving");
        p1 = patient(101L, 1001L, "P1");
        p2 = patient(102L, 1002L, "P2");
        p3 = patient(103L, 1003L, "P3");

        when(availabilityRepository.findByDoctorIdAndDayOfWeek(10L, TODAY.getDayOfWeek()))
                .thenReturn(Optional.of(new DoctorAvailability(doctor, TODAY.getDayOfWeek(),
                        LocalTime.of(9, 0), LocalTime.of(17, 0), true, NOW)));
        when(recordRepository.findByDoctorIdOrderByEndTimeDescIdDesc(eq(10L), any())).thenReturn(List.of());
    }

    @Test
    void averageUsesDefaultWhenNoHistoryOrFewerThanFiveRecords() {
        assertEquals(12.0, service.computeAverageMinutes(List.of(), 12));
        assertEquals(12.0, service.computeAverageMinutes(List.of(20, 20, 20, 20), 12));
        assertEquals(10.0, service.computeAverageMinutes(List.of(10, 10, 10, 10, 10), 12));
        assertEquals(15.0, service.computeAverageMinutes(List.of(10, 20, 10, 20, 15, 15), 12));
    }

    @Test
    void specExampleAndServingOverrunAndNoServing() {
        // Spec example: avg 12, serving 5 min in, 2 waiting ahead -> 7 + 24 = 31
        assertEquals(31, service.computeEstimateMinutes(12.0, NOW.minusMinutes(5), 2, NOW));
        // 0 waiting ahead, nobody serving -> 0
        assertEquals(0, service.computeEstimateMinutes(12.0, null, 0, NOW));
        // 1 waiting ahead, nobody serving -> 12
        assertEquals(12, service.computeEstimateMinutes(12.0, null, 1, NOW));
        // Serving overrun (25 min elapsed vs avg 12) -> remaining clamped to 2 + 2*12 = 26
        assertEquals(26, service.computeEstimateMinutes(12.0, NOW.minusMinutes(25), 2, NOW));
    }

    @Test
    void calculatesForWaitingAndServingAndBlocksOtherPatient() {
        QueueEntry serving = entry(1L, pServing, "Q001", 1, AppointmentStatus.SERVING, NOW.minusMinutes(5));
        QueueEntry w1 = entry(2L, p1, "Q002", 2, AppointmentStatus.WAITING, null);
        QueueEntry w2 = entry(3L, p2, "Q003", 3, AppointmentStatus.WAITING, null);
        QueueEntry w3 = entry(4L, p3, "Q004", 4, AppointmentStatus.WAITING, null);

        when(queueEntryRepository.findById(4L)).thenReturn(Optional.of(w3));
        when(queueEntryRepository.findByDoctorIdAndQueueDateAndStatusOrderByQueueSequenceAscIdAsc(
                10L, TODAY, AppointmentStatus.WAITING)).thenReturn(List.of(w1, w2, w3));
        when(queueEntryRepository.findFirstByDoctorIdAndQueueDateAndStatus(10L, TODAY, AppointmentStatus.SERVING))
                .thenReturn(Optional.of(serving));

        // 5 recent records averaging 12 min
        when(recordRepository.findByDoctorIdOrderByEndTimeDescIdDesc(eq(10L), any())).thenReturn(List.of(
                record(10), record(14), record(12), record(12), record(12)
        ));

        AuthenticatedUser p3Actor = new AuthenticatedUser(1003L, "p3@test.com", "P3", Role.PATIENT);
        WaitingTimeResponse res = service.getWaitingTime(4L, p3Actor);
        assertTrue(res.available());
        assertEquals(31, res.estimatedMinutes());
        assertEquals("about 31 min", res.displayMessage());
        assertEquals(2, res.patientsAhead());

        // Serving patient gets 0
        WaitingTimeResponse servingRes = service.calculateForEntry(serving);
        assertTrue(servingRes.available());
        assertEquals(0, servingRes.estimatedMinutes());

        // Other patient gets 403
        AuthenticatedUser p1Actor = new AuthenticatedUser(1001L, "p1@test.com", "P1", Role.PATIENT);
        ApiException ex = assertThrows(ApiException.class, () -> service.getWaitingTime(4L, p1Actor));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void returnsNoEstimateWhenDoctorUnavailableOrInactiveOrCancelled() {
        QueueEntry w1 = entry(2L, p1, "Q002", 2, AppointmentStatus.WAITING, null);
        doctor.setActive(false);
        WaitingTimeResponse inactive = service.calculateForEntry(w1);
        assertFalse(inactive.available());
        assertNull(inactive.estimatedMinutes());

        doctor.setActive(true);
        when(availabilityRepository.findByDoctorIdAndDayOfWeek(10L, TODAY.getDayOfWeek()))
                .thenReturn(Optional.empty());
        WaitingTimeResponse unavailable = service.calculateForEntry(w1);
        assertFalse(unavailable.available());
        assertNull(unavailable.estimatedMinutes());

        when(availabilityRepository.findByDoctorIdAndDayOfWeek(10L, TODAY.getDayOfWeek()))
                .thenReturn(Optional.of(new DoctorAvailability(doctor, TODAY.getDayOfWeek(),
                        LocalTime.of(9, 0), LocalTime.of(17, 0), true, NOW)));
        QueueEntry cancelled = entry(9L, p2, "Q009", 9, AppointmentStatus.CANCELLED, null);
        WaitingTimeResponse cancelledRes = service.calculateForEntry(cancelled);
        assertFalse(cancelledRes.available());
        assertNull(cancelledRes.estimatedMinutes());
    }

    private Patient patient(Long id, Long userId, String name) {
        User u = new User(name, name.toLowerCase() + "@test.com", "hash", Role.PATIENT, true, NOW);
        ReflectionTestUtils.setField(u, "id", userId);
        Patient p = new Patient(u, name, "900", NOW);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    private QueueEntry entry(Long id, Patient p, String token, int seq, AppointmentStatus status, LocalDateTime servingStart) {
        Appointment a = new Appointment(p, doctor, clinic, TODAY, LocalTime.of(10, 0), LocalTime.of(10, 15), status, BookingType.ONLINE, NOW, NOW);
        QueueEntry e = new QueueEntry(a, doctor, p, clinic, TODAY, token, seq, status, NOW, NOW);
        e.setServingStartTime(servingStart);
        ReflectionTestUtils.setField(e, "id", id);
        return e;
    }

    private ConsultationRecord record(int minutes) {
        return new ConsultationRecord(null, doctor, p1, NOW.minusMinutes(minutes), NOW, minutes, NOW);
    }
}
