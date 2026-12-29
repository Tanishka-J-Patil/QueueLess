package com.queueless.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "token_counters")
public class TokenCounter {

    @EmbeddedId
    private TokenCounterId id;

    @MapsId("doctorId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "doctor_id", nullable = false)
    private Doctor doctor;

    @Column(name = "last_number", nullable = false)
    private int lastNumber;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected TokenCounter() {
    }

    public TokenCounter(TokenCounterId id, Doctor doctor, int lastNumber, LocalDateTime createdAt) {
        this.id = id;
        this.doctor = doctor;
        this.lastNumber = lastNumber;
        this.createdAt = createdAt;
    }

    public TokenCounterId getId() {
        return id;
    }

    public Doctor getDoctor() {
        return doctor;
    }

    public int getLastNumber() {
        return lastNumber;
    }

    public void setLastNumber(int lastNumber) {
        this.lastNumber = lastNumber;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
