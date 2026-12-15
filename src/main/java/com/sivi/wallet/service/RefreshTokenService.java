package com.sivi.wallet.service;

import com.sivi.wallet.entity.RefreshToken;

public interface RefreshTokenService {
    public RefreshToken createRefreshToken(Long userId);
    public RefreshToken rotateRefreshToken(String tokenStr);
    public void revokeToken(String tokenStr);
}