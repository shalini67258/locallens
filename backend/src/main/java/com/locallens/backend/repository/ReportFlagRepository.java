package com.locallens.backend.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.ReportFlag;

@Repository
public interface ReportFlagRepository extends JpaRepository<ReportFlag, Long> {

    boolean existsByPostIdAndFlaggerEmail(Long postId, String flaggerEmail);

    long countByFlaggerEmailAndCreatedAtAfter(String flaggerEmail, LocalDateTime after);

    List<ReportFlag> findByStatus(String status);

    List<ReportFlag> findByPostIdAndStatus(Long postId, String status);

    List<ReportFlag> findByPostIdInAndStatus(Collection<Long> postIds, String status);

    void deleteByPostId(Long postId);
}