package com.locallens.backend.repository;

<<<<<<< HEAD
import java.util.Collection;
=======
import java.util.Optional;
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.PostVerification;

@Repository
public interface PostVerificationRepository extends JpaRepository<PostVerification, Long> {
<<<<<<< HEAD

    boolean existsByPostIdAndUserEmailAndAction(Long postId, String userEmail, String action);

    // Confirm and Deny count as ONE choice per user
    boolean existsByPostIdAndUserEmailAndActionIn(Long postId, String userEmail, Collection<String> actions);
=======
    Optional<PostVerification> findByPostIdAndUserEmail(Long postId, String userEmail);
    Optional<PostVerification> findByPostIdAndUserEmailAndAction(Long postId, String userEmail, String action);
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
}