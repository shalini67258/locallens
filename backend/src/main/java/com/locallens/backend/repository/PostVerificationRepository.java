package com.locallens.backend.repository;

import java.util.Collection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.PostVerification;

@Repository
public interface PostVerificationRepository extends JpaRepository<PostVerification, Long> {

    boolean existsByPostIdAndUserEmailAndAction(Long postId, String userEmail, String action);

    // Confirm and Deny count as ONE choice per user
    boolean existsByPostIdAndUserEmailAndActionIn(Long postId, String userEmail, Collection<String> actions);

    // used when a report is deleted
    void deleteByPostId(Long postId);
}