package com.queueless.support;

import com.queueless.repository.AppointmentRepository;
import com.queueless.repository.ClinicRepository;
import com.queueless.repository.ConsultationRecordRepository;
import com.queueless.repository.DoctorAvailabilityRepository;
import com.queueless.repository.DoctorRepository;
import com.queueless.repository.PatientRepository;
import com.queueless.repository.QueueEntryRepository;
import com.queueless.repository.TokenCounterRepository;
import com.queueless.repository.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class TestDatabaseCleaner {

    private final JdbcTemplate jdbcTemplate;
    private final ConsultationRecordRepository consultationRecordRepository;
    private final QueueEntryRepository queueEntryRepository;
    private final TokenCounterRepository tokenCounterRepository;
    private final AppointmentRepository appointmentRepository;
    private final DoctorAvailabilityRepository doctorAvailabilityRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final ClinicRepository clinicRepository;

    public TestDatabaseCleaner(
            JdbcTemplate jdbcTemplate,
            ConsultationRecordRepository consultationRecordRepository,
            QueueEntryRepository queueEntryRepository,
            TokenCounterRepository tokenCounterRepository,
            AppointmentRepository appointmentRepository,
            DoctorAvailabilityRepository doctorAvailabilityRepository,
            DoctorRepository doctorRepository,
            PatientRepository patientRepository,
            UserRepository userRepository,
            ClinicRepository clinicRepository
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.consultationRecordRepository = consultationRecordRepository;
        this.queueEntryRepository = queueEntryRepository;
        this.tokenCounterRepository = tokenCounterRepository;
        this.appointmentRepository = appointmentRepository;
        this.doctorAvailabilityRepository = doctorAvailabilityRepository;
        this.doctorRepository = doctorRepository;
        this.patientRepository = patientRepository;
        this.userRepository = userRepository;
        this.clinicRepository = clinicRepository;
    }

    public void clean() {
        String dbName = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        if (dbName == null || !dbName.endsWith("_test")) {
            throw new IllegalStateException("Refusing to clean non-test database: " + dbName);
        }
        consultationRecordRepository.deleteAllInBatch();
        queueEntryRepository.deleteAllInBatch();
        tokenCounterRepository.deleteAllInBatch();
        appointmentRepository.deleteAllInBatch();
        doctorAvailabilityRepository.deleteAllInBatch();
        doctorRepository.deleteAllInBatch();
        patientRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        clinicRepository.deleteAllInBatch();
    }
}
