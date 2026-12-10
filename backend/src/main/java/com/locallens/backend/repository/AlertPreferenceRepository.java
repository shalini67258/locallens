package com.locallens.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.locallens.backend.model.AlertPreference;

@Repository
public interface AlertPreferenceRepository extends JpaRepository<AlertPreference, String> {
}