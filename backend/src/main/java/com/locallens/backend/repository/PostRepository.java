package com.locallens.backend.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.Post;

@Repository
public interface PostRepository extends JpaRepository<Post, Long> {

    List<Post> findByAreaIgnoreCase(String area);

    List<Post> findByCategoryIgnoreCase(String category);

    List<Post> findAllByOrderByCreatedAtDesc();

    Long countByCategory(String category);

    Long countByCredibility(String credibility);

    List<Post> findByPostedBy(String postedBy);

    // true if this exact photo is already attached to a DIFFERENT post
    boolean existsByImageHashAndIdNot(String imageHash, Long id);

    // all reports whose area contains the city text, newer than a time
    List<Post> findByAreaContainingIgnoreCaseAndCreatedAtAfterOrderByCreatedAtDesc(String city, LocalDateTime after);

    // same area + same category in the last X (used by the plain /api/posts list)
    @Query("SELECT p FROM Post p WHERE LOWER(p.area) LIKE LOWER(CONCAT('%', :areaKeyword, '%')) " +
           "AND p.category = :category AND p.createdAt > :after")
    List<Post> findSimilarPosts(
        @Param("areaKeyword") String areaKeyword,
        @Param("category") String category,
        @Param("after") LocalDateTime after
    );

    // same area + same category around ONE report's own date (the date-aware grouping)
    @Query("SELECT p FROM Post p WHERE LOWER(p.area) LIKE LOWER(CONCAT('%', :areaKeyword, '%')) " +
           "AND p.category = :category AND p.createdAt BETWEEN :from AND :to")
    List<Post> findSimilarPostsBetween(
        @Param("areaKeyword") String areaKeyword,
        @Param("category") String category,
        @Param("from") LocalDateTime from,
        @Param("to") LocalDateTime to
    );

    @Query("SELECT COUNT(DISTINCT p.area) FROM Post p")
    Long countDistinctAreas();
}