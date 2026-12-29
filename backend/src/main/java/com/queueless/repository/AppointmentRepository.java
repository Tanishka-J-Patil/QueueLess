package com.queueless.repository;

import com.queueless.entity.Appointment;
import com.queueless.enums.AppointmentStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
    List<Appointment> findByDoctorIdAndAppointmentDateAndStatusIn(
            Long doctorId,
            LocalDate appointmentDate,
            Collection<AppointmentStatus> statuses
    );

    List<Appointment> findByPatientIdAndAppointmentDateAndStatusIn(
            Long patientId,
            LocalDate appointmentDate,
            Collection<AppointmentStatus> statuses
    );

    List<Appointment> findByDoctorIdAndAppointmentDateOrderByStartTimeAscIdAsc(Long doctorId, LocalDate appointmentDate);
    Page<Appointment> findByAppointmentDateOrderByStartTimeAscIdAsc(LocalDate appointmentDate, Pageable pageable);
    Page<Appointment> findByPatientIdOrderByAppointmentDateDescStartTimeDescIdDesc(Long patientId, Pageable pageable);
    long countByAppointmentDateAndStatus(LocalDate appointmentDate, AppointmentStatus status);
    List<Appointment> findByAppointmentDate(LocalDate appointmentDate);
}
