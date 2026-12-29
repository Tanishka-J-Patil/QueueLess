package com.queueless.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import com.queueless.entity.User;
import com.queueless.enums.Role;
import com.queueless.repository.UserRepository;
import com.queueless.support.TestDatabaseCleaner;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
@Import(EndToEndAndAdminApiTest.FixedClockConfig.class)
class EndToEndAndAdminApiTest {

    // 2026-12-29 09:30 IST (Tuesday) -> 10:00 slot is 30 min away (within 60-min self check-in window)
    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-29T04:00:00Z");
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 29);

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
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private Clock clock;

    private String adminToken;
    private Long adminUserId;

    @BeforeEach
    void setUp() {
        RestAssured.baseURI = "http://localhost";
        RestAssured.port = port;
        databaseCleaner.clean();

        User admin = userRepository.save(new User(
                "Clinic Admin",
                "admin@clinic.test",
                passwordEncoder.encode("AdminPass123!"),
                Role.ADMIN,
                true,
                LocalDateTime.now(clock)
        ));
        adminUserId = admin.getId();
        adminToken = login("admin@clinic.test", "AdminPass123!");
    }

    @Test
    void endToEndRegisterBookCheckInStartCompleteAndReport() {
        // Admin configures clinic
        given().header("Authorization", "Bearer " + adminToken).contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "QueueLess Demo Clinic",
                        "address", "10 MG Road",
                        "contactNumber", "0801234567",
                        "openingTime", "09:00:00",
                        "closingTime", "17:00:00",
                        "slotMinutes", 15))
                .put("/api/admin/clinic").then().statusCode(200);

        // Admin creates doctor + sets Tuesday availability
        long doctorId = given().header("Authorization", "Bearer " + adminToken).contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "Dr. Meera",
                        "email", "meera@clinic.test",
                        "password", "DoctorPass123!",
                        "specialization", "General Medicine",
                        "contactNumber", "9000000001",
                        "defaultConsultationMinutes", 12))
                .post("/api/doctors").then().statusCode(201).extract().jsonPath().getLong("id");

        given().header("Authorization", "Bearer " + adminToken).contentType(ContentType.JSON)
                .body(Map.of("items", List.of(Map.of(
                        "dayOfWeek", TODAY.getDayOfWeek().name(),
                        "startTime", "09:00:00",
                        "endTime", "17:00:00",
                        "available", true))))
                .put("/api/doctors/" + doctorId + "/availability").then().statusCode(200);

        // Admin creates receptionist
        given().header("Authorization", "Bearer " + adminToken).contentType(ContentType.JSON)
                .body(Map.of("name", "Rec One", "email", "rec@clinic.test", "password", "RecPass123!"))
                .post("/api/admin/receptionists").then().statusCode(201);

        // Admin cannot deactivate self
        given().header("Authorization", "Bearer " + adminToken).contentType(ContentType.JSON)
                .body(Map.of("active", false))
                .patch("/api/admin/users/" + adminUserId + "/active").then().statusCode(409);

        // Patient registers -> logs in -> books today 10:00 -> self checks in
        given().contentType(ContentType.JSON)
                .body(Map.of("name", "Asha Patel", "email", "asha@e2e.test", "password", "Patient123!", "contactNumber", "9876543210"))
                .post("/api/auth/register").then().statusCode(201).body("user.role", equalTo("PATIENT"));

        String patientToken = login("asha@e2e.test", "Patient123!");
        String doctorToken = login("meera@clinic.test", "DoctorPass123!");

        // Non-admin blocked from admin endpoints
        given().header("Authorization", "Bearer " + patientToken)
                .get("/api/admin/dashboard").then().statusCode(403);

        long appointmentId = given().header("Authorization", "Bearer " + patientToken).contentType(ContentType.JSON)
                .body(Map.of("doctorId", doctorId, "appointmentDate", TODAY.toString(), "startTime", "10:00:00"))
                .post("/api/appointments").then().statusCode(201).extract().jsonPath().getLong("id");

        long queueEntryId = given().header("Authorization", "Bearer " + patientToken)
                .post("/api/queue/check-in/" + appointmentId).then().statusCode(201)
                .body("tokenNumber", equalTo("Q001"))
                .body("status", equalTo("WAITING"))
                .extract().jsonPath().getLong("id");

        // Patient sees waiting estimate before start
        given().header("Authorization", "Bearer " + patientToken)
                .get("/api/queue/my-status").then().statusCode(200)
                .body("[0].tokenNumber", equalTo("Q001"))
                .body("[0].position", equalTo(1))
                .body("[0].patientsAhead", equalTo(0))
                .body("[0].estimatedMinutes", equalTo(0));

        given().header("Authorization", "Bearer " + patientToken)
                .get("/api/queue/" + queueEntryId + "/waiting-time").then().statusCode(200)
                .body("available", equalTo(true))
                .body("displayMessage", equalTo("about 0 min"));

        // Doctor starts and completes consultation
        given().header("Authorization", "Bearer " + doctorToken)
                .post("/api/queue/" + queueEntryId + "/start").then().statusCode(200)
                .body("status", equalTo("SERVING"));

        given().header("Authorization", "Bearer " + patientToken)
                .get("/api/queue/my-status").then().statusCode(200)
                .body("[0].status", equalTo("SERVING"))
                .body("[0].estimatedMinutes", equalTo(0));

        given().header("Authorization", "Bearer " + doctorToken)
                .post("/api/queue/" + queueEntryId + "/complete").then().statusCode(200)
                .body("status", equalTo("COMPLETED"));

        // Patient sees completed status
        given().header("Authorization", "Bearer " + patientToken)
                .get("/api/queue/my-status").then().statusCode(200)
                .body("[0].status", equalTo("COMPLETED"));

        // Admin dashboard & daily report reflect completed appointment
        given().header("Authorization", "Bearer " + adminToken)
                .get("/api/admin/dashboard").then().statusCode(200)
                .body("activeDoctors", equalTo(1))
                .body("totalReceptionists", equalTo(1))
                .body("totalPatients", equalTo(1))
                .body("todayStatusCounts.COMPLETED", equalTo(1));

        given().header("Authorization", "Bearer " + adminToken)
                .get("/api/admin/reports/daily?date=" + TODAY).then().statusCode(200)
                .body("totalAppointments", equalTo(1))
                .body("onlineAppointments", equalTo(1))
                .body("walkInAppointments", equalTo(0))
                .body("statusCounts.COMPLETED", equalTo(1))
                .body("averageWaitMinutes", notNullValue());
    }

    private String login(String email, String password) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("email", email, "password", password))
                .post("/api/auth/login").then().statusCode(200)
                .extract().path("token");
    }
}
