package com.queueless.concurrency;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.queueless.dto.QueueDtos.QueueEntryResponse;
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
import com.queueless.repository.DoctorAvailabilityRepository;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.PatientRepository;
import com.queueless.repository.UserRepository;
import com.queueless.security.AuthenticatedUser;
import com.queueless.service.QueueService;
import com.queueless.support.TestDatabaseCleaner;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class QueueConcurrencyTest {

    private static final int TRIALS = 20;

    @Autowired private TestDatabaseCleaner databaseCleaner;
    @Autowired private QueueService queueService;
    @Autowired private ClinicRepository clinicRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private DoctorAvailabilityRepository availabilityRepository;
    @Autowired private PatientRepository patientRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private Clock clock;

    private Clinic clinic;
    private Doctor doctor;
    private AuthenticatedUser receptionist;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        databaseCleaner.clean();
        LocalDateTime now = LocalDateTime.now(clock);
        today = LocalDate.now(clock);
        clinic = clinicRepository.save(new Clinic("Test Clinic", "1 Main St", "9999999999",
                LocalTime.of(8, 0), LocalTime.of(20, 0), 15, now));
        User docUser = userRepository.save(new User("Dr. Conc", "dconc@test.com", "hash", Role.DOCTOR, true, now));
        doctor = doctorRepository.save(new Doctor(docUser, "General", "9000000001", 15, true, now));
        availabilityRepository.save(new DoctorAvailability(
                doctor, today.getDayOfWeek(), LocalTime.of(8, 0), LocalTime.of(20, 0), true, now));
        User recUser = userRepository.save(new User("Rec", "rec@test.com", "hash", Role.RECEPTIONIST, true, now));
        receptionist = new AuthenticatedUser(recUser.getId(), recUser.getEmail(), recUser.getName(), Role.RECEPTIONIST);
    }

    @Test
    void twoCallNextRequestsAllowExactlyOneWinnerAcross20Trials() throws InterruptedException {
        for (int trial = 0; trial < TRIALS; trial++) {
            databaseCleaner.clean();
            LocalDateTime now = LocalDateTime.now(clock);
            clinic = clinicRepository.save(new Clinic("Test Clinic", "1 Main St", "9999999999",
                    LocalTime.of(8, 0), LocalTime.of(20, 0), 15, now));
            User docUser = userRepository.save(new User("Dr. Conc", "dconc" + trial + "@test.com", "hash", Role.DOCTOR, true, now));
            doctor = doctorRepository.save(new Doctor(docUser, "General", "9000000001", 15, true, now));
            User recUser = userRepository.save(new User("Rec", "rec" + trial + "@test.com", "hash", Role.RECEPTIONIST, true, now));
            receptionist = new AuthenticatedUser(recUser.getId(), recUser.getEmail(), recUser.getName(), Role.RECEPTIONIST);

            for (int i = 0; i < 2; i++) {
                Appointment appt = saveBooked("P" + trial + "_" + i, LocalTime.of(9, 0).plusMinutes(i * 15L));
                queueService.checkIn(appt.getId(), receptionist);
            }

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(2);
            AtomicInteger ok = new AtomicInteger();
            AtomicInteger conflict = new AtomicInteger();

            ExecutorService pool = Executors.newFixedThreadPool(2);
            for (int i = 0; i < 2; i++) {
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        start.await();
                        queueService.callNext(doctor.getId());
                        ok.incrementAndGet();
                    } catch (ApiException ex) {
                        if (ex.getStatus() == HttpStatus.CONFLICT) {
                            conflict.incrementAndGet();
                        }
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

            assertEquals(1, ok.get(), "Trial " + trial + ": exactly 1 call-next must succeed");
            assertEquals(1, conflict.get(), "Trial " + trial + ": exactly 1 call-next must conflict");
        }
    }

    @Test
    void twentySimultaneousCheckInsProduceUniqueContiguousTokens() throws InterruptedException {
        int count = 20;
        List<Long> appointmentIds = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Appointment appt = saveBooked("C" + i, LocalTime.of(8, 0).plusMinutes(i * 15L));
            appointmentIds.add(appt.getId());
        }

        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(count);
        Set<String> tokens = ConcurrentHashMap.newKeySet();
        AtomicInteger errors = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(count);
        for (Long appointmentId : appointmentIds) {
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    QueueEntryResponse res = queueService.checkIn(appointmentId, receptionist);
                    tokens.add(res.tokenNumber());
                } catch (Exception ex) {
                    errors.incrementAndGet();
                } finally {
                    done.countDown();
                }
            });
        }
        ready.await();
        start.countDown();
        done.await();
        pool.shutdown();

        assertEquals(0, errors.get(), "Expected zero errors during 20 concurrent check-ins");
        assertEquals(count, tokens.size(), "Expected 20 unique tokens");
        for (int i = 1; i <= count; i++) {
            String expected = String.format("Q%03d", i);
            assertEquals(true, tokens.contains(expected), "Missing token " + expected);
        }
    }

    private Appointment saveBooked(String name, LocalTime startTime) {
        LocalDateTime now = LocalDateTime.now(clock);
        User u = userRepository.save(new User(name, name.toLowerCase() + System.nanoTime() + "@test.com", "hash", Role.PATIENT, true, now));
        Patient p = patientRepository.save(new Patient(u, name, "9000000000", now));
        return appointmentRepository.save(new Appointment(
                p,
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
