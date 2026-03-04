package com.fleettrack.security.service;

import com.fleettrack.domain.entity.User;
import com.fleettrack.domain.repository.UserRepository;
import com.fleettrack.security.jwt.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final JwtTokenProvider tokenProvider;
    private final PasswordEncoder passwordEncoder;

    public record LoginRequest(String email, String password) {}
    public record TokenResponse(String accessToken, String refreshToken, String role, String tenantId) {}

    public TokenResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new RuntimeException("Invalid credentials"));

        if (!user.isActive()) {
            throw new RuntimeException("Account disabled");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new RuntimeException("Invalid credentials");
        }

        String accessToken = tokenProvider.generateAccessToken(
                user.getId(), user.getTenantId(), user.getEmail(), user.getRole().name());
        String refreshToken = tokenProvider.generateRefreshToken(user.getId());

        return new TokenResponse(accessToken, refreshToken,
                user.getRole().name(), user.getTenantId().toString());
    }
}

