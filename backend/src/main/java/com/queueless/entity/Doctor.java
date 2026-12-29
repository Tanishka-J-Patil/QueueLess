package com.queueless.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "doctors")
public class Doctor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(nullable = false, length = 120)
    private String specialization;

    @Column(name = "contact_number", length = 30)
    private String contactNumber;

    @Column(name = "default_consultation_minutes", nullable = false)
    private int defaultConsultationMinutes;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Doctor() {
    }

    public Doctor(
            User user,
            String specialization,
            String contactNumber,
            int defaultConsultationMinutes,
            boolean active,
            LocalDateTime createdAt
    ) {
        this.user = user;
        this.specialization = specialization;
        this.contactNumber = contactNumber;
        this.defaultConsultationMinutes = defaultConsultationMinutes;
        this.active = active;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getSpecialization() {
        return specialization;
    }

    public void setSpecialization(String specialization) {
        this.specialization = specialization;
    }

    public String getContactNumber() {
        return contactNumber;
    }

    public void setContactNumber(String contactNumber) {
        this.contactNumber = contactNumber;
    }

    public int getDefaultConsultationMinutes() {
        return defaultConsultationMinutes;
    }

    public void setDefaultConsultationMinutes(int defaultConsultationMinutes) {
        this.defaultConsultationMinutes = defaultConsultationMinutes;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
