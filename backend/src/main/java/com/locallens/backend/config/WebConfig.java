package com.locallens.backend.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path dir = Paths.get("uploads").toAbsolutePath();
        try {
            Files.createDirectories(dir);
        } catch (IOException ignored) {
        }

        String location = dir.toUri().toString();
        if (!location.endsWith("/")) {
            location += "/";
        }

        // http://localhost:8080/uploads/xyz.jpg  ->  backend/uploads/xyz.jpg
        registry.addResourceHandler("/uploads/**").addResourceLocations(location);
    }
}
