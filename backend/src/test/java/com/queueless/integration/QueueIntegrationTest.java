package com.queueless.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.queueless.dto.QueueDtos.MyQueueStatusResponse;
import com.queueless.dto.QueueDtos.QueueEntryResponse;
import com.queueless.dto.QueueDtos.ReorderRequest;
import com.queueless.dto.QueueDtos.WalkInRequest;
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
import com.queueless.repository.ClinicRepository;
import com.queueless.repository.ConsultationRecordRepository;
import com.queueless.repository.DoctorAvailabilityRepository;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.PatientRepository;
import com.queueless.repository.UserRepository;
import com.queueless.security.AuthenticatedUser;
import com.queueless.service.AppointmentService;
import com.queueless.service.QueueService;
import com.queueless.support.TestDatabaseCleaner;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class QueueIntegrationTest {

    @Autowired private TestDatabaseCleaner databaseCleaner;
    @Autowired private QueueService queueService;
    @Autowired private AppointmentService appointmentService;
    @Autowired private ClinicRepository clinicRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private DoctorAvailabilityRepository availabilityRepository;
    @Autowired private PatientRepository patientRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private ConsultationRecordRepository consultationRecordRepository;
    @Autowired private Clock clock;

    private Clinic clinic;
    private Doctor doc1;
    private Doctor doc2;
    private AuthenticatedUser doc1Actor;
    private AuthenticatedUser doc2Actor;
    private AuthenticatedUser receptionist;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        databaseCleaner.clean();
        LocalDateTime now = LocalDateTime.now(clock);
        today = LocalDate.now(clock);

        clinic = clinicRepository.save(new Clinic("Test Clinic", "1 Main St", "9999999999",
                LocalTime.of(8, 0), LocalTime.of(20, 0), 15, now));

        User d1u = userRepository.save(new User("Dr. One", "d1@test.com", "hash", Role.DOCTOR, true, now));
        doc1 = doctorRepository.save(new Doctor(d1u, "General", "9000000001", 12, true, now));
        availabilityRepository.save(new DoctorAvailability(
                doc1, today.getDayOfWeek(), LocalTime.of(8, 0), LocalTime.of(20, 0), true, now));
        doc1Actor = new AuthenticatedUser(d1u.getId(), d1u.getEmail(), d1u.getName(), Role.DOCTOR);

        User d2u = userRepository.save(new User("Dr. Two", "d2@test.com", "hash", Role.DOCTOR, true, now));
        doc2 = doctorRepository.save(new Doctor(d2u, "ENT", "9000000002", 15, true, now));
        availabilityRepository.save(new DoctorAvailability(
                doc2, today.getDayOfWeek(), LocalTime.of(8, 0), LocalTime.of(20, 0), true, now));
        doc2Actor = new AuthenticatedUser(d2u.getId(), d2u.getEmail(), d2u.getName(), Role.DOCTOR);

        User ru = userRepository.save(new User("Rec", "rec@test.com", "hash", Role.RECEPTIONIST, true, now));
        receptionist = new AuthenticatedUser(ru.getId(), ru.getEmail(), ru.getName(), Role.RECEPTIONIST);
    }

    @Test
    void tokensOrderWalkInAndReorderPreserveRules() {
        Patient p1 = newPatient("P1");
        Patient p2 = newPatient("P2");
        Patient p3 = newPatient("P3");
        Patient p4 = newPatient("P4");

        // Walk-in first -> Q001
        QueueEntryResponse walkIn = queueService.createWalkIn(new WalkInRequest(doc1.getId(), null, "Walk In", "9111111111"));
        assertEquals("Q001", walkIn.tokenNumber());

        // Online 10:30 -> Q002, placed ahead of walk-in
        Appointment a1030 = saveBooked(p1, doc1, LocalTime.of(10, 30));
        QueueEntryResponse q1030 = queueService.checkIn(a1030.getId(), receptionist);
        assertEquals("Q002", q1030.tokenNumber());

        // Online 10:00 -> Q003, placed before 10:30 and ahead of walk-in
        Appointment a1000 = saveBooked(p2, doc1, LocalTime.of(10, 0));
        QueueEntryResponse q1000 = queueService.checkIn(a1000.getId(), receptionist);
        assertEquals("Q003", q1000.tokenNumber());

        List<Long> order1 = queueService.getDoctorQueue(doc1.getId(), today, receptionist).stream()
                .map(QueueEntryResponse::id).toList();
        assertEquals(List.of(q1000.id(), q1030.id(), walkIn.id()), order1);

        // Duplicate check-in -> 409
        ApiException dup = assertThrows(ApiException.class, () -> queueService.checkIn(a1000.getId(), receptionist));
        assertEquals(HttpStatus.CONFLICT, dup.getStatus());

        // Receptionist reorders: [q1030, q1000, walkIn] (all marked manually_reordered = true)
        List<QueueEntryResponse> reordered = queueService.reorder(
                doc1.getId(), new ReorderRequest(List.of(q1030.id(), q1000.id(), walkIn.id())));
        assertTrue(reordered.stream().allMatch(QueueEntryResponse::manuallyReordered));

        // Online 10:15 checks in -> all existing are manually reordered, so q1015 appends at the end
        Appointment a1015 = saveBooked(p3, doc1, LocalTime.of(10, 15));
        QueueEntryResponse q1015 = queueService.checkIn(a1015.getId(), receptionist);
        List<Long> order2 = queueService.getDoctorQueue(doc1.getId(), today, receptionist).stream()
                .map(QueueEntryResponse::id).toList();
        assertEquals(List.of(q1030.id(), q1000.id(), walkIn.id(), q1015.id()), order2);

        // Online 11:00 checks in after q1015 (not manually reordered) -> appended after q1015
        Appointment a1100 = saveBooked(p4, doc1, LocalTime.of(11, 0));
        QueueEntryResponse q1100 = queueService.checkIn(a1100.getId(), receptionist);
        assertEquals("Q005", q1100.tokenNumber());

        // Online 10:05 checks in -> skips manually reordered [q1030, q1000, walkIn], inserts before non-manual q1015 (later slot)
        Patient p5 = newPatient("P5");
        Appointment a1005 = saveBooked(p5, doc1, LocalTime.of(10, 5));
        QueueEntryResponse q1005 = queueService.checkIn(a1005.getId(), receptionist);
        List<Long> order3 = queueService.getDoctorQueue(doc1.getId(), today, receptionist).stream()
                .map(QueueEntryResponse::id).toList();
        assertEquals(List.of(q1030.id(), q1000.id(), walkIn.id(), q1005.id(), q1015.id(), q1100.id()), order3);

        // Cancel q1015; next check-in token is Q007 (never reused!)
        AuthenticatedUser p3Actor = new AuthenticatedUser(p3.getUser().getId(), p3.getUser().getEmail(), p3.getFullName(), Role.PATIENT);
        appointmentService.cancel(a1015.getId(), p3Actor);
        Patient p6 = newPatient("P6");
        Appointment a1115 = saveBooked(p6, doc1, LocalTime.of(11, 15));
        QueueEntryResponse q1115 = queueService.checkIn(a1115.getId(), receptionist);
        assertEquals("Q007", q1115.tokenNumber());
    }

    @Test
    void walkInRejectedWhenPatientHasActiveAppointmentWithSameDoctorToday() {
        Patient p1 = newPatient("DupPatient");
        Appointment activeSameDoc = saveBooked(p1, doc1, LocalTime.of(10, 0));

        // Same doctor today -> 409 DUPLICATE_ACTIVE_APPOINTMENT
        ApiException dup = assertThrows(ApiException.class,
                () -> queueService.createWalkIn(new WalkInRequest(doc1.getId(), p1.getId(), null, null)));
        assertEquals(HttpStatus.CONFLICT, dup.getStatus());
        assertEquals("DUPLICATE_ACTIVE_APPOINTMENT", dup.getCode());

        // Different doctor today -> allowed (walk-in has null startTime, no time-slot overlap)
        QueueEntryResponse otherDoc = queueService.createWalkIn(new WalkInRequest(doc2.getId(), p1.getId(), null, null));
        assertEquals("Q001", otherDoc.tokenNumber());

        // Cancel same-doctor appointment -> walk-in with doc1 now allowed
        AuthenticatedUser p1Actor = new AuthenticatedUser(p1.getUser().getId(), p1.getUser().getEmail(), p1.getFullName(), Role.PATIENT);
        appointmentService.cancel(activeSameDoc.getId(), p1Actor);
        QueueEntryResponse afterCancel = queueService.createWalkIn(new WalkInRequest(doc1.getId(), p1.getId(), null, null));
        assertEquals("Q001", afterCancel.tokenNumber());
    }

    @Test
    void callNextStartCompleteNoShowAndIsolation() {
        Patient p1 = newPatient("Alice");
        Patient p2 = newPatient("Bob");
        Patient p3 = newPatient("Cara");

        Appointment a1 = saveBooked(p1, doc1, LocalTime.of(10, 0));
        Appointment a2 = saveBooked(p2, doc1, LocalTime.of(10, 15));
        Appointment a3 = saveBooked(p3, doc2, LocalTime.of(10, 0));

        QueueEntryResponse q1 = queueService.checkIn(a1.getId(), receptionist);
        QueueEntryResponse q2 = queueService.checkIn(a2.getId(), receptionist);
        QueueEntryResponse q3 = queueService.checkIn(a3.getId(), receptionist);

        // Independent queues per doctor: doc2 starts Q001 too
        assertEquals("Q001", q1.tokenNumber());
        assertEquals("Q001", q3.tokenNumber());

        // Patient my-status shows own position and patientsAhead
        AuthenticatedUser p2Actor = new AuthenticatedUser(p2.getUser().getId(), p2.getUser().getEmail(), p2.getFullName(), Role.PATIENT);
        List<MyQueueStatusResponse> p2Status = queueService.getMyStatus(p2Actor);
        assertEquals(1, p2Status.size());
        assertEquals(2, p2Status.get(0).position());
        assertEquals(1, p2Status.get(0).patientsAhead());

        // Doctor cannot start non-first entry or another doctor's entry
        ApiException notFirst = assertThrows(ApiException.class, () -> queueService.startConsultation(q2.id(), doc1Actor));
        assertEquals(HttpStatus.CONFLICT, notFirst.getStatus());
        ApiException wrongDoc = assertThrows(ApiException.class, () -> queueService.startConsultation(q3.id(), doc1Actor));
        assertEquals(HttpStatus.FORBIDDEN, wrongDoc.getStatus());

        // Call next -> q1 SERVING
        QueueEntryResponse serving = queueService.callNext(doc1.getId());
        assertEquals(AppointmentStatus.SERVING, serving.status());
        assertEquals(q1.id(), serving.id());

        // Second call-next -> 409
        ApiException alreadyServing = assertThrows(ApiException.class, () -> queueService.callNext(doc1.getId()));
        assertEquals(HttpStatus.CONFLICT, alreadyServing.getStatus());

        // SERVING -> NO_SHOW rejected
        ApiException noShowServing = assertThrows(ApiException.class, () -> queueService.markQueueNoShow(q1.id()));
        assertEquals(HttpStatus.CONFLICT, noShowServing.getStatus());

        // Complete writes consultation record, does not auto-start q2
        QueueEntryResponse completed = queueService.completeConsultation(q1.id(), doc1Actor);
        assertEquals(AppointmentStatus.COMPLETED, completed.status());
        assertEquals(1, consultationRecordRepository.count());
        assertTrue(queueService.getDoctorQueue(doc1.getId(), today, doc1Actor).stream()
                .filter(e -> e.id().equals(q2.id()))
                .allMatch(e -> e.status() == AppointmentStatus.WAITING));

        // Doc2's queue unaffected
        QueueEntryResponse doc2Serving = queueService.startConsultation(q3.id(), doc2Actor);
        assertEquals(AppointmentStatus.SERVING, doc2Serving.status());

        // BOOKED -> NO_SHOW rejected if before slot + 15 min
        Appointment futureBooked = saveBooked(newPatient("Dan"), doc1, LocalTime.now(clock).plusHours(2));
        ApiException tooEarly = assertThrows(ApiException.class, () -> queueService.markAppointmentNoShow(futureBooked.getId()));
        assertEquals(HttpStatus.CONFLICT, tooEarly.getStatus());
    }

    private Patient newPatient(String name) {
        LocalDateTime now = LocalDateTime.now(clock);
        User u = userRepository.save(new User(name, name.toLowerCase() + System.nanoTime() + "@test.com", "hash", Role.PATIENT, true, now));
        return patientRepository.save(new Patient(u, name, "9000000000", now));
    }

    private Appointment saveBooked(Patient patient, Doctor doctor, LocalTime startTime) {
        LocalDateTime now = LocalDateTime.now(clock);
        return appointmentRepository.save(new Appointment(
                patient,
                doctor,
                clinic,
                today,
                startTime,
                startTime.plusMinutes(15),
                AppointmentStatus.BOOKED,
                BookingType.ONLINE,
                now,
                now
        ));
    }
}
