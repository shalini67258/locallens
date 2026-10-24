package com.locallens.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.Comment;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {
<<<<<<< HEAD

    List<Comment> findByPostIdOrderByCreatedAtAsc(Long postId);

    Long countByPostIdAndAiVerdict(Long postId, String aiVerdict);

    boolean existsByPostIdAndCommentedBy(Long postId, String commentedBy);
=======
    List<Comment> findByPostIdOrderByCreatedAtAsc(Long postId);
    Long countByPostIdAndAiVerdict(Long postId, String aiVerdict);
>>>>>>> 9fe02c858a4dba6a331f0cb1d1164f665d8806b0
}