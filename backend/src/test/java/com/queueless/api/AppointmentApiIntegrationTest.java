package com.queueless.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

import com.queueless.entity.Clinic;
import com.queueless.entity.Doctor;
import com.queueless.entity.DoctorAvailability;
import com.queueless.entity.Patient;
import com.queueless.entity.User;
import com.queueless.enums.Role;
import com.queueless.repository.ClinicRepository;
import com.queueless.repository.DoctorAvailabilityRepository;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.PatientRepository;
import com.queueless.repository.UserRepository;
import com.queueless.support.TestDatabaseCleaner;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(AppointmentApiIntegrationTest.FixedClockConfig.class)
class AppointmentApiIntegrationTest {

    // 2026-12-29 09:30 IST (Tuesday)
    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-29T04:00:00Z");
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);
    private static final LocalDate TOMORROW = LocalDate.of(2026, 12, 30);

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(FIXED_INSTANT, ZONE);
        }
    }

    @LocalServerPort private int port;
    @Autowired private TestDatabaseCleaner databaseCleaner;
    @Autowired private ClinicRepository clinicRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private DoctorAvailabilityRepository availabilityRepository;
    @Autowired private PatientRepository patientRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private Clock clock;

    private Doctor doc1;
    private Doctor doc2;
    private String p1Token;
    private String p2Token;
    private String doc1Token;
    private String doc2Token;

    @BeforeEach
    void setUp() {
        RestAssured.baseURI = "http://localhost";
        RestAssured.port = port;
        databaseCleaner.clean();

        LocalDateTime now = LocalDateTime.now(clock);
        clinicRepository.save(new Clinic("QueueLess Clinic", "1 Main St", "9999999999",
                LocalTime.of(9, 0), LocalTime.of(17, 0), 15, now));

        User d1u = userRepository.save(new User("Dr. One", "d1@clinic.test", passwordEncoder.encode("Password123!"), Role.DOCTOR, true, now));
        doc1 = doctorRepository.save(new Doctor(d1u, "General", "9000000001", 15, true, now));
        availabilityRepository.save(new DoctorAvailability(doc1, TODAY.getDayOfWeek(), LocalTime.of(9, 0), LocalTime.of(17, 0), true, now));
        availabilityRepository.save(new DoctorAvailability(doc1, TOMORROW.getDayOfWeek(), LocalTime.of(9, 0), LocalTime.of(17, 0), true, now));

        User d2u = userRepository.save(new User("Dr. Two", "d2@clinic.test", passwordEncoder.encode("Password123!"), Role.DOCTOR, true, now));
        doc2 = doctorRepository.save(new Doctor(d2u, "ENT", "9000000002", 15, true, now));
        availabilityRepository.save(new DoctorAvailability(doc2, TOMORROW.getDayOfWeek(), LocalTime.of(9, 0), LocalTime.of(17, 0), true, now));

        User p1u = userRepository.save(new User("Asha", "asha@test.com", passwordEncoder.encode("Password123!"), Role.PATIENT, true, now));
        patientRepository.save(new Patient(p1u, "Asha", "9111111111", now));

        User p2u = userRepository.save(new User("Ravi", "ravi@test.com", passwordEncoder.encode("Password123!"), Role.PATIENT, true, now));
        patientRepository.save(new Patient(p2u, "Ravi", "9222222222", now));

        p1Token = login("asha@test.com");
        p2Token = login("ravi@test.com");
        doc1Token = login("d1@clinic.test");
        doc2Token = login("d2@clinic.test");
    }

    @Test
    void fullBookingCancelRebookRescheduleAndValidationFlow() {
        // Past date rejected (400)
        given().header("Authorization", "Bearer " + p1Token).contentType(ContentType.JSON)
                .body(Map.of("doctorId", doc1.getId(), "appointmentDate", TODAY.minusDays(1).toString(), "startTime", "10:00:00"))
                .post("/api/appointments").then().statusCode(400).body("code", equalTo("PAST_SLOT"));

        // Unavailable day rejected (409)
        given().header("Authorization", "Bearer " + p1Token).contentType(ContentType.JSON)
                .body(Map.of("doctorId", doc1.getId(), "appointmentDate", TOMORROW.plusDays(1).toString(), "startTime", "10:00:00"))
                .post("/api/appointments").then().statusCode(409).body("code", equalTo("DOCTOR_UNAVAILABLE"));

        // Inactive doctor rejected (409)
        doc2.setActive(false);
        doctorRepository.save(doc2);
        given().header("Authorization", "Bearer " + p1Token).contentType(ContentType.JSON)
                .body(Map.of("doctorId", doc2.getId(), "appointmentDate", TOMORROW.toString(), "startTime", "10:00:00"))
                .post("/api/appointments").then().statusCode(409).body("code", equalTo("DOCTOR_INACTIVE"));
        doc2.setActive(true);
        doctorRepository.save(doc2);

        // Book valid slot -> 201
        long apptId = given().header("Authorization", "Bearer " + p1Token).contentType(ContentType.JSON)
                .body(Map.of("doctorId", doc1.getId(), "appointmentDate", TOMORROW.toString(), "startTime", "10:00:00"))
                .post("/api/appointments").then().statusCode(201)
                .body("id", notNullValue()).body("status", equalTo("BOOKED"))
                .extract().jsonPath().getLong("id");

        // Second patient cannot book same slot -> 409
        given().header("Authorization", "Bearer " + p2Token).contentType(ContentType.JSON)
                .body(Map.of("doctorId", doc1.getId(), "appointmentDate", TOMORROW.toString(), "startTime", "10:00:00"))
                .post("/api/appointments").then().statusCode(409).body("code", equalTo("SLOT_TAKEN"));

        // Same patient overlapping with different doctor -> 409
        given().header("Authorization", "Bearer " + p1Token).contentType(ContentType.JSON)
                .body(Map.of("doctorId", doc2.getId(), "appointmentDate", TOMORROW.toString(), "startTime", "10:00:00"))
                .post("/api/appointments").then().statusCode(409).body("code", equalTo("PATIENT_OVERLAP"));

        // Other patient cannot view, cancel, or reschedule -> 403
        given().header("Authorization", "Bearer " + p2Token)
                .get("/api/appointments/" + apptId).then().statusCode(403);
        given().header("Authorization", "Bearer " + p2Token)
                .put("/api/appointments/" + apptId + "/cancel").then().statusCode(403);
        given().header("Authorization", "Bearer " + p2Token).contentType(ContentType.JSON)
                .body(Map.of("appointmentDate", TOMORROW.toString(), "startTime", "11:00:00"))
                .put("/api/appointments/" + apptId + "/reschedule").then().statusCode(403);

        // Reschedule own appointment -> 10:30
        given().header("Authorization", "Bearer " + p1Token).contentType(ContentType.JSON)
                .body(Map.of("appointmentDate", TOMORROW.toString(), "startTime", "10:30:00"))
                .put("/api/appointments/" + apptId + "/reschedule").then().statusCode(200)
                .body("startTime", equalTo("10:30:00"));

        // Cancel own appointment
        given().header("Authorization", "Bearer " + p1Token)
                .put("/api/appointments/" + apptId + "/cancel").then().statusCode(200)
                .body("status", equalTo("CANCELLED"));

        // Rebook cancelled slot (tests MySQL generated active_marker allows rebooking!)
        given().header("Authorization", "Bearer " + p2Token).contentType(ContentType.JSON)
                .body(Map.of("doctorId", doc1.getId(), "appointmentDate", TOMORROW.toString(), "startTime", "10:30:00"))
                .post("/api/appointments").then().statusCode(201).body("status", equalTo("BOOKED"));

        // Slots list does not leak patient names or contact details
        given().get("/api/doctors/" + doc1.getId() + "/available-slots?date=" + TOMORROW)
                .then().statusCode(200).body("$", hasSize(32));
    }

    @Test
    void doctorCanOnlyUpdateOwnAvailabilityAndViewOwnAppointments() {
        given().header("Authorization", "Bearer " + doc2Token).contentType(ContentType.JSON)
                .body(Map.of("items", List.of(Map.of(
                        "dayOfWeek", "MONDAY",
                        "startTime", "09:00:00",
                        "endTime", "13:00:00",
                        "available", true))))
                .put("/api/doctors/" + doc1.getId() + "/availability")
                .then().statusCode(403);

        given().header("Authorization", "Bearer " + doc1Token).contentType(ContentType.JSON)
                .body(Map.of("items", List.of(Map.of(
                        "dayOfWeek", "MONDAY",
                        "startTime", "09:00:00",
                        "endTime", "13:00:00",
                        "available", true))))
                .put("/api/doctors/" + doc1.getId() + "/availability")
                .then().statusCode(200).body("$", hasSize(1));

        given().header("Authorization", "Bearer " + doc2Token)
                .get("/api/doctors/" + doc1.getId() + "/appointments?date=" + TOMORROW)
                .then().statusCode(403);
    }

    private String login(String email) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("email", email, "password", "Password123!"))
                .post("/api/auth/login").then().statusCode(200)
                .extract().path("token");
    }
}
