package com.locallens.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.Comment;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {

    List<Comment> findByPostIdOrderByCreatedAtAsc(Long postId);

    Long countByPostIdAndAiVerdict(Long postId, String aiVerdict);

    boolean existsByPostIdAndCommentedBy(Long postId, String commentedBy);

    // used when a report is deleted, so no orphan comments stay behind
    void deleteByPostId(Long postId);
}