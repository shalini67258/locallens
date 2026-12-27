package com.locallens.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// lets the background map-position job run
@Configuration
@EnableScheduling
public class SchedulingConfig {
}