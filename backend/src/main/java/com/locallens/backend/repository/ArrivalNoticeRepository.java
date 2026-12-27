package com.locallens.backend.repository;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.ArrivalNotice;

@Repository
public interface ArrivalNoticeRepository extends JpaRepository<ArrivalNotice, Long> {

    boolean existsByUserEmailAndCityKeyAndSentAtAfter(String userEmail, String cityKey, LocalDateTime after);

    long countByUserEmailAndSentAtAfter(String userEmail, LocalDateTime after);
}