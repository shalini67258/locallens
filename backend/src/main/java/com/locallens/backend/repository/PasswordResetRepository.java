package com.locallens.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.PasswordReset;

@Repository
public interface PasswordResetRepository extends JpaRepository<PasswordReset, String> {
}