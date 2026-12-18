package com.locallens.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.PendingSignup;

@Repository
public interface PendingSignupRepository extends JpaRepository<PendingSignup, String> {
}