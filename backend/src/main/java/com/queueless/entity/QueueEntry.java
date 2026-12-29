package com.queueless.entity;

import com.queueless.enums.AppointmentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "queue_entries")
public class QueueEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false, unique = true)
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "doctor_id", nullable = false)
    private Doctor doctor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "clinic_id", nullable = false)
    private Clinic clinic;

    @Column(name = "queue_date", nullable = false)
    private LocalDate queueDate;

    @Column(name = "token_number", nullable = false, length = 10)
    private String tokenNumber;

    @Column(name = "queue_sequence", nullable = false)
    private int queueSequence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AppointmentStatus status;

    @Column(name = "check_in_time", nullable = false)
    private LocalDateTime checkInTime;

    @Column(name = "serving_start_time")
    private LocalDateTime servingStartTime;

    @Column(name = "completed_time")
    private LocalDateTime completedTime;

    @Column(name = "manually_reordered", nullable = false)
    private boolean manuallyReordered = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected QueueEntry() {
    }

    public QueueEntry(
            Appointment appointment,
            Doctor doctor,
            Patient patient,
            Clinic clinic,
            LocalDate queueDate,
            String tokenNumber,
            int queueSequence,
            AppointmentStatus status,
            LocalDateTime checkInTime,
            LocalDateTime createdAt
    ) {
        this.appointment = appointment;
        this.doctor = doctor;
        this.patient = patient;
        this.clinic = clinic;
        this.queueDate = queueDate;
        this.tokenNumber = tokenNumber;
        this.queueSequence = queueSequence;
        this.status = status;
        this.checkInTime = checkInTime;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Appointment getAppointment() {
        return appointment;
    }

    public Doctor getDoctor() {
        return doctor;
    }

    public Patient getPatient() {
        return patient;
    }

    public Clinic getClinic() {
        return clinic;
    }

    public LocalDate getQueueDate() {
        return queueDate;
    }

    public String getTokenNumber() {
        return tokenNumber;
    }

    public int getQueueSequence() {
        return queueSequence;
    }

    public void setQueueSequence(int queueSequence) {
        this.queueSequence = queueSequence;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public void setStatus(AppointmentStatus status) {
        this.status = status;
    }

    public LocalDateTime getCheckInTime() {
        return checkInTime;
    }

    public LocalDateTime getServingStartTime() {
        return servingStartTime;
    }

    public void setServingStartTime(LocalDateTime servingStartTime) {
        this.servingStartTime = servingStartTime;
    }

    public LocalDateTime getCompletedTime() {
        return completedTime;
    }

    public void setCompletedTime(LocalDateTime completedTime) {
        this.completedTime = completedTime;
    }

    public boolean isManuallyReordered() {
        return manuallyReordered;
    }

    public void setManuallyReordered(boolean manuallyReordered) {
        this.manuallyReordered = manuallyReordered;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
