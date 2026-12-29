package com.queueless.concurrency;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.queueless.dto.AppointmentResponse.CreateAppointmentRequest;
import com.queueless.entity.Clinic;
import com.queueless.entity.Doctor;
import com.queueless.entity.DoctorAvailability;
import com.queueless.entity.Patient;
import com.queueless.entity.User;
import com.queueless.enums.Role;
import com.queueless.exception.ApiException;
import com.queueless.repository.AppointmentRepository;
import com.queueless.repository.ClinicRepository;
import com.queueless.repository.DoctorAvailabilityRepository;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.PatientRepository;
import com.queueless.repository.UserRepository;
import com.queueless.security.AuthenticatedUser;
import com.queueless.service.AppointmentService;
import com.queueless.support.TestDatabaseCleaner;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class AppointmentConcurrencyTest {

    private static final int TRIALS = 20;
    private static final int THREADS = 8;

    @Autowired private AppointmentService appointmentService;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private DoctorAvailabilityRepository availabilityRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private PatientRepository patientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ClinicRepository clinicRepository;
    @Autowired private TestDatabaseCleaner databaseCleaner;
    @Autowired private Clock clock;

    private Doctor doctor;
    private List<AuthenticatedUser> actors;
    private LocalDate bookingDate;

    @BeforeEach
    void setUp() {
        databaseCleaner.clean();

        LocalDateTime now = LocalDateTime.now(clock);
        bookingDate = LocalDate.now(clock).plusDays(1);
        clinicRepository.save(new Clinic("Test Clinic", "1 Main St", "9999999999",
                LocalTime.of(9, 0), LocalTime.of(17, 0), 15, now));

        User docUser = userRepository.save(new User("Dr. Test", "doc@test.com", "hash", Role.DOCTOR, true, now));
        doctor = doctorRepository.save(new Doctor(docUser, "General", "9000000000", 15, true, now));
        availabilityRepository.save(new DoctorAvailability(
                doctor, bookingDate.getDayOfWeek(), LocalTime.of(9, 0), LocalTime.of(17, 0), true, now));

        actors = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            User u = userRepository.save(new User("Patient " + i, "p" + i + "@test.com", "hash", Role.PATIENT, true, now));
            patientRepository.save(new Patient(u, "Patient " + i, "90000000" + i, now));
            actors.add(new AuthenticatedUser(u.getId(), u.getEmail(), u.getName(), Role.PATIENT));
        }
    }

    @Test
    void exactlyOnePatientSucceedsBookingSameSlotAcross20Trials() throws InterruptedException {
        LocalTime slot = LocalTime.of(10, 0);
        for (int trial = 0; trial < TRIALS; trial++) {
            appointmentRepository.deleteAll();
            CountDownLatch ready = new CountDownLatch(THREADS);
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(THREADS);
            AtomicInteger successes = new AtomicInteger();
            AtomicInteger conflicts = new AtomicInteger();

            ExecutorService pool = Executors.newFixedThreadPool(THREADS);
            for (int i = 0; i < THREADS; i++) {
                AuthenticatedUser actor = actors.get(i);
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                        appointmentService.book(new CreateAppointmentRequest(doctor.getId(), null, bookingDate, slot), actor);
                        successes.incrementAndGet();
                    } catch (ApiException ex) {
                        if (ex.getStatus() == HttpStatus.CONFLICT) {
                            conflicts.incrementAndGet();
                        }
                    } catch (DataIntegrityViolationException ex) {
                        conflicts.incrementAndGet();
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            ready.await();
            start.countDown();
            done.await();
            pool.shutdown();

            assertEquals(1, successes.get(), "Trial " + trial + " should allow exactly 1 booking");
            assertEquals(THREADS - 1, conflicts.get(), "Trial " + trial + " should return conflict for all losers");
        }
    }
}
