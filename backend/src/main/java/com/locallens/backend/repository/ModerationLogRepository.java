package com.locallens.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.ModerationLog;

@Repository
public interface ModerationLogRepository extends JpaRepository<ModerationLog, Long> {

    List<ModerationLog> findTop20ByOrderByCreatedAtDesc();
}