package com.locallens.backend.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.AlertLog;

@Repository
public interface AlertLogRepository extends JpaRepository<AlertLog, Long> {

    // how many alert emails this person received since the given time
    long countByRecipientEmailAndSentAtAfter(String recipientEmail, LocalDateTime after);

    // was this person already alerted about this kind of incident in this place recently?
    boolean existsByRecipientEmailAndCategoryAndAreaKeyAndSentAtAfter(
        String recipientEmail, String category, String areaKey, LocalDateTime after);

    // how many different reports of this reporter caused an alert broadcast since the given time
    @Query("SELECT COUNT(DISTINCT a.postId) FROM AlertLog a WHERE a.reporterEmail = :reporter AND a.sentAt > :after")
    long countBroadcastsByReporter(@Param("reporter") String reporter, @Param("after") LocalDateTime after);

    // the last alerts sent to one person (shown in their profile)
    List<AlertLog> findTop10ByRecipientEmailOrderBySentAtDesc(String recipientEmail);
}