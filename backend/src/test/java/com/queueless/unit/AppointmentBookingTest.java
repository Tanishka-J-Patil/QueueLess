package com.queueless.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.queueless.dto.AppointmentResponse;
import com.queueless.dto.AppointmentResponse.CreateAppointmentRequest;
import com.queueless.dto.AppointmentResponse.RescheduleRequest;
import com.queueless.entity.Appointment;
import com.queueless.entity.Clinic;
import com.queueless.entity.Doctor;
import com.queueless.entity.DoctorAvailability;
import com.queueless.entity.Patient;
import com.queueless.entity.User;
import com.queueless.enums.AppointmentStatus;
import com.queueless.enums.BookingType;
import com.queueless.enums.Role;
import com.queueless.exception.ApiException;
import com.queueless.repository.AppointmentRepository;
import com.queueless.repository.DoctorAvailabilityRepository;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.PatientRepository;
import com.queueless.repository.QueueEntryRepository;
import com.queueless.security.AuthenticatedUser;
import com.queueless.service.AppointmentService;
import com.queueless.service.ClinicService;
import java.time.Clock;
import java.time.DayOfWeek;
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

class AppointmentBookingTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    // 2026-12-29 10:00 IST (Tuesday)
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T04:30:00Z"), ZONE);
    private static final LocalDate TOMORROW = LocalDate.of(2026, 12, 30);

    private AppointmentRepository appointmentRepository;
    private DoctorRepository doctorRepository;
    private PatientRepository patientRepository;
    private DoctorAvailabilityRepository availabilityRepository;
    private QueueEntryRepository queueEntryRepository;
    private ClinicService clinicService;
    private AppointmentService service;

    private Clinic clinic;
    private Doctor doctor;
    private Patient patient1;
    private Patient patient2;
    private AuthenticatedUser actor1;
    private AuthenticatedUser actor2;

    @BeforeEach
    void setUp() {
        appointmentRepository = mock(AppointmentRepository.class);
        doctorRepository = mock(DoctorRepository.class);
        patientRepository = mock(PatientRepository.class);
        availabilityRepository = mock(DoctorAvailabilityRepository.class);
        queueEntryRepository = mock(QueueEntryRepository.class);
        clinicService = mock(ClinicService.class);
        service = new AppointmentService(
                appointmentRepository,
                doctorRepository,
                patientRepository,
                availabilityRepository,
                queueEntryRepository,
                clinicService,
                CLOCK
        );

        LocalDateTime now = LocalDateTime.now(CLOCK);
        clinic = new Clinic("QueueLess Clinic", "1 Main Rd", "9999999999",
                LocalTime.of(9, 0), LocalTime.of(17, 0), 15, now);
        ReflectionTestUtils.setField(clinic, "id", 1L);

        User docUser = new User("Dr. Rao", "rao@clinic.test", "hash", Role.DOCTOR, true, now);
        ReflectionTestUtils.setField(docUser, "id", 10L);
        doctor = new Doctor(docUser, "General", "9000000001", 15, true, now);
        ReflectionTestUtils.setField(doctor, "id", 100L);

        User u1 = new User("Asha", "asha@test.com", "hash", Role.PATIENT, true, now);
        ReflectionTestUtils.setField(u1, "id", 21L);
        patient1 = new Patient(u1, "Asha", "9000000011", now);
        ReflectionTestUtils.setField(patient1, "id", 201L);

        User u2 = new User("Ravi", "ravi@test.com", "hash", Role.PATIENT, true, now);
        ReflectionTestUtils.setField(u2, "id", 22L);
        patient2 = new Patient(u2, "Ravi", "9000000012", now);
        ReflectionTestUtils.setField(patient2, "id", 202L);

        actor1 = new AuthenticatedUser(21L, "asha@test.com", "Asha", Role.PATIENT);
        actor2 = new AuthenticatedUser(22L, "ravi@test.com", "Ravi", Role.PATIENT);

        when(clinicService.getRequiredClinicEntity()).thenReturn(clinic);
        when(doctorRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(doctor));
        when(patientRepository.findByUserId(21L)).thenReturn(Optional.of(patient1));
        when(patientRepository.findByIdForUpdate(201L)).thenReturn(Optional.of(patient1));
        when(patientRepository.findByUserId(22L)).thenReturn(Optional.of(patient2));
        when(patientRepository.findByIdForUpdate(202L)).thenReturn(Optional.of(patient2));
        when(availabilityRepository.findByDoctorIdAndDayOfWeek(100L, TOMORROW.getDayOfWeek()))
                .thenReturn(Optional.of(new DoctorAvailability(doctor, TOMORROW.getDayOfWeek(),
                        LocalTime.of(9, 0), LocalTime.of(13, 0), true, now)));
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> {
            Appointment a = inv.getArgument(0);
            if (a.getId() == null) {
                ReflectionTestUtils.setField(a, "id", 500L);
            }
            return a;
        });
    }

    @Test
    void booksValidSlot() {
        AppointmentResponse response = service.book(
                new CreateAppointmentRequest(100L, null, TOMORROW, LocalTime.of(10, 0)),
                actor1
        );
        assertEquals(AppointmentStatus.BOOKED, response.status());
        assertEquals(LocalTime.of(10, 15), response.endTime());
        assertEquals(BookingType.ONLINE, response.bookingType());
    }

    @Test
    void rejectsDoubleBookingWith409() {
        Appointment taken = new Appointment(patient2, doctor, clinic, TOMORROW,
                LocalTime.of(10, 0), LocalTime.of(10, 15),
                AppointmentStatus.BOOKED, BookingType.ONLINE,
                LocalDateTime.now(CLOCK), LocalDateTime.now(CLOCK));
        ReflectionTestUtils.setField(taken, "id", 400L);
        when(appointmentRepository.findByDoctorIdAndAppointmentDateAndStatusIn(eq(100L), eq(TOMORROW), any()))
                .thenReturn(List.of(taken));

        ApiException ex = assertThrows(ApiException.class, () -> service.book(
                new CreateAppointmentRequest(100L, null, TOMORROW, LocalTime.of(10, 0)), actor1));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("SLOT_TAKEN", ex.getCode());
    }

    @Test
    void rejectsPatientOverlapWith409() {
        Appointment existing = new Appointment(patient1, doctor, clinic, TOMORROW,
                LocalTime.of(10, 0), LocalTime.of(10, 15),
                AppointmentStatus.BOOKED, BookingType.ONLINE,
                LocalDateTime.now(CLOCK), LocalDateTime.now(CLOCK));
        ReflectionTestUtils.setField(existing, "id", 401L);
        when(appointmentRepository.findByPatientIdAndAppointmentDateAndStatusIn(eq(201L), eq(TOMORROW), any()))
                .thenReturn(List.of(existing));

        ApiException ex = assertThrows(ApiException.class, () -> service.book(
                new CreateAppointmentRequest(100L, null, TOMORROW, LocalTime.of(10, 0)), actor1));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertEquals("PATIENT_OVERLAP", ex.getCode());
    }

    @Test
    void rejectsPastDateAndBeyond30Days() {
        ApiException past = assertThrows(ApiException.class, () -> service.book(
                new CreateAppointmentRequest(100L, null, LocalDate.of(2026, 12, 28), LocalTime.of(10, 0)), actor1));
        assertEquals(HttpStatus.BAD_REQUEST, past.getStatus());

        ApiException far = assertThrows(ApiException.class, () -> service.book(
                new CreateAppointmentRequest(100L, null, LocalDate.of(2027, 2, 1), LocalTime.of(10, 0)), actor1));
        assertEquals(HttpStatus.BAD_REQUEST, far.getStatus());
    }

    @Test
    void rejectsInactiveDoctorUnavailableDayAndBadBoundary() {
        doctor.setActive(false);
        ApiException inactive = assertThrows(ApiException.class, () -> service.book(
                new CreateAppointmentRequest(100L, null, TOMORROW, LocalTime.of(10, 0)), actor1));
        assertEquals(HttpStatus.CONFLICT, inactive.getStatus());

        doctor.setActive(true);
        LocalDate thursday = TOMORROW.plusDays(1);
        when(availabilityRepository.findByDoctorIdAndDayOfWeek(100L, DayOfWeek.THURSDAY))
                .thenReturn(Optional.empty());
        ApiException unavail = assertThrows(ApiException.class, () -> service.book(
                new CreateAppointmentRequest(100L, null, thursday, LocalTime.of(10, 0)), actor1));
        assertEquals(HttpStatus.CONFLICT, unavail.getStatus());

        ApiException misaligned = assertThrows(ApiException.class, () -> service.book(
                new CreateAppointmentRequest(100L, null, TOMORROW, LocalTime.of(10, 7)), actor1));
        assertEquals(HttpStatus.BAD_REQUEST, misaligned.getStatus());

        ApiException outside = assertThrows(ApiException.class, () -> service.book(
                new CreateAppointmentRequest(100L, null, TOMORROW, LocalTime.of(15, 0)), actor1));
        assertEquals(HttpStatus.CONFLICT, outside.getStatus());
    }

    @Test
    void cancelAndRescheduleEnforceOwnershipAndState() {
        Appointment appt = new Appointment(patient1, doctor, clinic, TOMORROW,
                LocalTime.of(10, 0), LocalTime.of(10, 15),
                AppointmentStatus.BOOKED, BookingType.ONLINE,
                LocalDateTime.now(CLOCK), LocalDateTime.now(CLOCK));
        ReflectionTestUtils.setField(appt, "id", 600L);
        when(appointmentRepository.findById(600L)).thenReturn(Optional.of(appt));
        when(queueEntryRepository.findByAppointmentId(600L)).thenReturn(Optional.empty());

        ApiException otherCancel = assertThrows(ApiException.class, () -> service.cancel(600L, actor2));
        assertEquals(HttpStatus.FORBIDDEN, otherCancel.getStatus());

        ApiException otherView = assertThrows(ApiException.class, () -> service.getById(600L, actor2));
        assertEquals(HttpStatus.FORBIDDEN, otherView.getStatus());

        AppointmentResponse rescheduled = service.reschedule(600L,
                new RescheduleRequest(TOMORROW, LocalTime.of(10, 30)), actor1);
        assertEquals(LocalTime.of(10, 30), rescheduled.startTime());

        AppointmentResponse cancelled = service.cancel(600L, actor1);
        assertEquals(AppointmentStatus.CANCELLED, cancelled.status());

        ApiException rescheduleAfterCancel = assertThrows(ApiException.class, () -> service.reschedule(600L,
                new RescheduleRequest(TOMORROW, LocalTime.of(11, 0)), actor1));
        assertEquals(HttpStatus.CONFLICT, rescheduleAfterCancel.getStatus());
    }
}
