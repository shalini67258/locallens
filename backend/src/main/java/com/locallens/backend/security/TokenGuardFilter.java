package com.locallens.backend.security;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.locallens.backend.repository.RevokedTokenRepository;
import com.locallens.backend.repository.UserRepository;
import com.locallens.backend.service.AuthService;
import com.locallens.backend.service.ProfileService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

// A token that was logged out, expired, or belongs to an account that no longer exists is treated as NOT LOGGED IN:
// the Authorization header is hidden from the controllers, so they answer "please login" (and public pages keep working).
// A valid token also makes sure the member has a profile row (this records the registration date).
@Component
public class TokenGuardFilter extends OncePerRequestFilter {

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RevokedTokenRepository revokedRepository;

    @Autowired
    private ProfileService profileService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ") && header.length() > 7) {
            String token = header.substring(7);
            boolean usable = true;
            try {
                String email = jwtUtil.extractEmail(token);
                if (email == null || userRepository.findByEmail(email).isEmpty()) usable = false;
                if (usable && revokedRepository.existsById(AuthService.sha256(token))) usable = false;
                if (usable) {
                    try {
                        profileService.ensure(email);
                    } catch (Exception ignored) {
                        // a profile row problem must never block a request
                    }
                }
            } catch (Exception e) {
                usable = false;
            }
            if (!usable) {
                chain.doFilter(new WithoutAuthorization(request), response);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static class WithoutAuthorization extends HttpServletRequestWrapper {

        WithoutAuthorization(HttpServletRequest request) {
            super(request);
        }

        @Override
        public String getHeader(String name) {
            return "Authorization".equalsIgnoreCase(name) ? null : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            return "Authorization".equalsIgnoreCase(name) ? Collections.<String>emptyEnumeration() : super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            List<String> names = Collections.list(super.getHeaderNames());
            names.removeIf(n -> "Authorization".equalsIgnoreCase(n));
            return Collections.enumeration(names);
        }
    }
}