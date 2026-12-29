package com.queueless.repository;

import com.queueless.entity.QueueEntry;
import com.queueless.enums.AppointmentStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QueueEntryRepository extends JpaRepository<QueueEntry, Long> {
    Optional<QueueEntry> findByAppointmentId(Long appointmentId);
    List<QueueEntry> findByDoctorIdAndQueueDateOrderByQueueSequenceAscIdAsc(Long doctorId, LocalDate queueDate);
    List<QueueEntry> findByDoctorIdAndQueueDateAndStatusOrderByQueueSequenceAscIdAsc(
            Long doctorId,
            LocalDate queueDate,
            AppointmentStatus status
    );
    Optional<QueueEntry> findFirstByDoctorIdAndQueueDateAndStatusOrderByQueueSequenceAscIdAsc(
            Long doctorId,
            LocalDate queueDate,
            AppointmentStatus status
    );
    List<QueueEntry> findByPatientIdAndQueueDateOrderByCheckInTimeDesc(Long patientId, LocalDate queueDate);
    long countByQueueDateAndStatus(LocalDate queueDate, AppointmentStatus status);
    boolean existsByDoctorIdAndStatus(Long doctorId, AppointmentStatus status);
    Optional<QueueEntry> findFirstByDoctorIdAndQueueDateAndStatus(Long doctorId, LocalDate queueDate, AppointmentStatus status);
    List<QueueEntry> findByQueueDate(LocalDate queueDate);
}
