package com.queueless.repository;

import com.queueless.entity.ConsultationRecord;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsultationRecordRepository extends JpaRepository<ConsultationRecord, Long> {
    List<ConsultationRecord> findByDoctorIdOrderByEndTimeDescIdDesc(Long doctorId, Pageable pageable);
}
