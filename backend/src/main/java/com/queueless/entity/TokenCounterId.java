package com.queueless.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

@Embeddable
public class TokenCounterId implements Serializable {

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    @Column(name = "queue_date", nullable = false)
    private LocalDate queueDate;

    protected TokenCounterId() {
    }

    public TokenCounterId(Long doctorId, LocalDate queueDate) {
        this.doctorId = doctorId;
        this.queueDate = queueDate;
    }

    public Long getDoctorId() {
        return doctorId;
    }

    public LocalDate getQueueDate() {
        return queueDate;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TokenCounterId that)) {
            return false;
        }
        return Objects.equals(doctorId, that.doctorId) && Objects.equals(queueDate, that.queueDate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(doctorId, queueDate);
    }
}
