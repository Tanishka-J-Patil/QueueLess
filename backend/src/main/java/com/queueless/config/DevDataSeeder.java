package com.queueless.config;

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
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("dev")
public class DevDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    private final ClinicRepository clinicRepository;
    private final UserRepository userRepository;
    private final DoctorRepository doctorRepository;
    private final DoctorAvailabilityRepository availabilityRepository;
    private final PatientRepository patientRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public DevDataSeeder(
            ClinicRepository clinicRepository,
            UserRepository userRepository,
            DoctorRepository doctorRepository,
            DoctorAvailabilityRepository availabilityRepository,
            PatientRepository patientRepository,
            PasswordEncoder passwordEncoder,
            Clock clock
    ) {
        this.clinicRepository = clinicRepository;
        this.userRepository = userRepository;
        this.doctorRepository = doctorRepository;
        this.availabilityRepository = availabilityRepository;
        this.patientRepository = patientRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (clinicRepository.count() == 0) {
            clinicRepository.save(new Clinic(
                    "QueueLess Demo Clinic",
                    "12 Wellness Avenue, Bengaluru",
                    "080-4000-1234",
                    LocalTime.of(9, 0),
                    LocalTime.of(17, 0),
                    15,
                    now
            ));
        }

        if (doctorRepository.count() == 0) {
            seedDoctor("Dr. Ananya Rao", "doctor1@queueless.local", "Doctor@123", "General Medicine", "9000000101", 12, now);
            seedDoctor("Dr. Rohan Iyer", "doctor2@queueless.local", "Doctor@123", "Pediatrics", "9000000102", 15, now);
        }

        if (!userRepository.existsByEmailIgnoreCase("reception@queueless.local")) {
            userRepository.save(new User(
                    "Priya Nair",
                    "reception@queueless.local",
                    passwordEncoder.encode("Reception@123"),
                    Role.RECEPTIONIST,
                    true,
                    now
            ));
        }

        if (!userRepository.existsByEmailIgnoreCase("patient@queueless.local")) {
            User patientUser = userRepository.save(new User(
                    "Karan Mehta",
                    "patient@queueless.local",
                    passwordEncoder.encode("Patient@123"),
                    Role.PATIENT,
                    true,
                    now
            ));
            patientRepository.save(new Patient(patientUser, "Karan Mehta", "9800000101", now));
        }

        log.info("Dev demo data check complete");
    }

    private void seedDoctor(
            String name,
            String email,
            String rawPassword,
            String specialization,
            String contact,
            int defaultMinutes,
            LocalDateTime now
    ) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        User user = userRepository.save(new User(name, email, passwordEncoder.encode(rawPassword), Role.DOCTOR, true, now));
        Doctor doctor = doctorRepository.save(new Doctor(user, specialization, contact, defaultMinutes, true, now));
        List<DayOfWeek> days = List.of(
                DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY
        );
        for (DayOfWeek day : days) {
            availabilityRepository.save(new DoctorAvailability(
                    doctor, day, LocalTime.of(9, 0), LocalTime.of(17, 0), true, now));
        }
    }
}
