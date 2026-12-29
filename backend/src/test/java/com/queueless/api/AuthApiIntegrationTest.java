package com.queueless.api;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.queueless.entity.User;
import com.queueless.enums.Role;
import com.queueless.repository.UserRepository;
import com.queueless.support.TestDatabaseCleaner;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(AuthApiIntegrationTest.RoleProbeConfig.class)
class AuthApiIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TestDatabaseCleaner databaseCleaner;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Clock clock;

    @BeforeEach
    void setUp() {
        RestAssured.baseURI = "http://localhost";
        RestAssured.port = port;
        databaseCleaner.clean();
    }

    @Test
    void registerCreatesHashedPatientAndIgnoresAdminRoleInBody() {
        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "Asha Patel",
                        "email", "asha@example.com",
                        "password", "Password123!",
                        "contactNumber", "9876543210",
                        "role", "ADMIN"
                ))
                .when()
                .post("/api/auth/register")
                .then()
                .statusCode(201)
                .body("token", notNullValue())
                .body("user.role", equalTo("PATIENT"));

        User saved = userRepository.findByEmailIgnoreCase("asha@example.com").orElseThrow();
        assertNotEquals("Password123!", saved.getPasswordHash());
        assertTrue(passwordEncoder.matches("Password123!", saved.getPasswordHash()));
    }

    @Test
    void registerDuplicateEmailReturns409() {
        seedUser("asha@example.com", Role.PATIENT, true);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "Asha Two",
                        "email", "asha@example.com",
                        "password", "Password123!"
                ))
                .when()
                .post("/api/auth/register")
                .then()
                .statusCode(409)
                .body("code", equalTo("EMAIL_ALREADY_EXISTS"));
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void allFourRolesCanLoginAndReadMe(Role role) {
        String email = role.name().toLowerCase() + "@example.com";
        seedUser(email, role, true);

        String token = given()
                .contentType(ContentType.JSON)
                .body(Map.of("email", email, "password", "Password123!"))
                .when()
                .post("/api/auth/login")
                .then()
                .statusCode(200)
                .body("user.role", equalTo(role.name()))
                .extract()
                .path("token");

        given()
                .header("Authorization", "Bearer " + token)
                .when()
                .get("/api/auth/me")
                .then()
                .statusCode(200)
                .body("email", equalTo(email))
                .body("role", equalTo(role.name()));
    }

    @Test
    void wrongPasswordReturns401() {
        seedUser("asha@example.com", Role.PATIENT, true);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of("email", "asha@example.com", "password", "wrongpass"))
                .when()
                .post("/api/auth/login")
                .then()
                .statusCode(401)
                .body("code", equalTo("INVALID_CREDENTIALS"));
    }

    @Test
    void unauthenticatedRequestReturns401() {
        given()
                .when()
                .get("/api/auth/me")
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHORIZED"));
    }

    @Test
    void deactivatedUserIsRejectedOnLoginAndExistingJwt() {
        User user = seedUser("asha@example.com", Role.PATIENT, true);
        String token = login("asha@example.com");

        user.setActive(false);
        userRepository.save(user);

        given()
                .header("Authorization", "Bearer " + token)
                .when()
                .get("/api/auth/me")
                .then()
                .statusCode(401);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of("email", "asha@example.com", "password", "Password123!"))
                .when()
                .post("/api/auth/login")
                .then()
                .statusCode(401);
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"PATIENT", "RECEPTIONIST", "DOCTOR"})
    void nonAdminGets403OnAdminRoute(Role role) {
        String email = role.name().toLowerCase() + "@example.com";
        seedUser(email, role, true);
        String token = login(email);

        given()
                .header("Authorization", "Bearer " + token)
                .when()
                .get("/api/admin/probe")
                .then()
                .statusCode(403)
                .body("code", equalTo("FORBIDDEN"));
    }

    @Test
    void roleSpecificEndpointsEnforce403PerRole() {
        for (Role role : Role.values()) {
            seedUser(role.name().toLowerCase() + "@example.com", role, true);
        }
        String patientToken = login("patient@example.com");
        String receptionistToken = login("receptionist@example.com");
        String doctorToken = login("doctor@example.com");
        String adminToken = login("admin@example.com");

        given().header("Authorization", "Bearer " + adminToken).get("/api/admin/probe").then().statusCode(200);
        given().header("Authorization", "Bearer " + doctorToken).get("/api/probe/doctor").then().statusCode(200);
        given().header("Authorization", "Bearer " + patientToken).get("/api/probe/doctor").then().statusCode(403);
        given().header("Authorization", "Bearer " + receptionistToken).get("/api/probe/patient").then().statusCode(403);
        given().header("Authorization", "Bearer " + patientToken).get("/api/probe/receptionist").then().statusCode(403);
    }

    private User seedUser(String email, Role role, boolean active) {
        User user = new User(
                role.name() + " User",
                email,
                passwordEncoder.encode("Password123!"),
                role,
                active,
                LocalDateTime.now(clock)
        );
        return userRepository.save(user);
    }

    private String login(String email) {
        return given()
                .contentType(ContentType.JSON)
                .body(Map.of("email", email, "password", "Password123!"))
                .when()
                .post("/api/auth/login")
                .then()
                .statusCode(200)
                .extract()
                .path("token");
    }

    @TestConfiguration
    static class RoleProbeConfig {

        @RestController
        @RequestMapping("/api")
        static class ProbeController {

            @GetMapping("/admin/probe")
            @PreAuthorize("hasRole('ADMIN')")
            public String adminProbe() {
                return "ok";
            }

            @GetMapping("/probe/doctor")
            @PreAuthorize("hasRole('DOCTOR')")
            public String doctorProbe() {
                return "ok";
            }

            @GetMapping("/probe/receptionist")
            @PreAuthorize("hasRole('RECEPTIONIST')")
            public String receptionistProbe() {
                return "ok";
            }

            @GetMapping("/probe/patient")
            @PreAuthorize("hasRole('PATIENT')")
            public String patientProbe() {
                return "ok";
            }
        }
    }
}
