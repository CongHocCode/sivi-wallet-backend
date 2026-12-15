package com.sivi.wallet.service.impl;

import com.sivi.wallet.entity.RefreshToken;
import com.sivi.wallet.exception.AppException;
import com.sivi.wallet.exception.ErrorCode;
import com.sivi.wallet.repository.RefreshTokenRepository;
import com.sivi.wallet.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class RefreshTokenServiceImpl implements RefreshTokenService {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Value("${jwt.refresh-expiration-ms}")
    private long refreshExpirationMs;

    private final RefreshTokenRepository refreshTokenRepository;

    // 1. Create a new opaque UUID refresh token in database
    @Override
    @Transactional
    public RefreshToken createRefreshToken(Long userId) {
        RefreshToken refreshToken = RefreshToken.builder()
                .userId(userId)
                .token(UUID.randomUUID().toString())
                .expiryDate(LocalDateTime.now(VIETNAM_ZONE).plus(Duration.ofMillis(refreshExpirationMs)))
                .revoked(false)
                .build();

        return refreshTokenRepository.save(refreshToken);
    }

    // 2. Verify old refresh token and rotate to a brand-new one (One-time use)
    @Override
    @Transactional
    public RefreshToken rotateRefreshToken(String tokenStr) {
        RefreshToken oldToken = refreshTokenRepository.findByToken(tokenStr)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REFRESH_TOKEN));

        // Reject if already revoked (protects against stolen token reuse)
        if (oldToken.isRevoked()) {
            log.warn("Attempted reuse of revoked refresh token for userId: {}", oldToken.getUserId());
            throw new AppException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        // Reject if expired
        if (oldToken.getExpiryDate().isBefore(LocalDateTime.now(VIETNAM_ZONE))) {
            oldToken.setRevoked(true);
            refreshTokenRepository.save(oldToken);
            throw new AppException(ErrorCode.REFRESH_TOKEN_EXPIRED);
        }

        // Token Rotation: revoke old token and issue a new one
        oldToken.setRevoked(true);
        refreshTokenRepository.save(oldToken);

        return createRefreshToken(oldToken.getUserId());
    }

    // 3. Revoke token on logout
    @Override
    @Transactional
    public void revokeToken(String tokenStr) {
        refreshTokenRepository.findByToken(tokenStr).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.setRevoked(true);
                refreshTokenRepository.save(token);
                log.info("Revoked refresh token for userId: {}", token.getUserId());
            }
        });
    }
}