package com.sivi.wallet.service.impl;

import com.sivi.wallet.dto.auth.AuthRequest;
import com.sivi.wallet.dto.auth.AuthResponse;
import com.sivi.wallet.dto.auth.RefreshTokenRequest;
import com.sivi.wallet.dto.auth.UserResponse;
import com.sivi.wallet.entity.RefreshToken;
import com.sivi.wallet.entity.User;
import com.sivi.wallet.entity.Wallet;
import com.sivi.wallet.enums.WalletType;
import com.sivi.wallet.exception.AppException;
import com.sivi.wallet.exception.ErrorCode;
import com.sivi.wallet.repository.UserRepository;
import com.sivi.wallet.repository.WalletRepository;
import com.sivi.wallet.security.JwtTokenProvider;
import com.sivi.wallet.service.AuthService;
import com.sivi.wallet.service.RefreshTokenService;
import com.sivi.wallet.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final AuthenticationManager authenticationManager;
    private final RefreshTokenService refreshTokenService;

    @Override
    @Transactional
    public AuthResponse register(AuthRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new AppException(ErrorCode.USER_ALREADY_EXISTS);
        }

        User user = User.builder()
                .username(request.getUsername())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName())
                .isGuest(false)
                .build();

        User savedUser = userRepository.save(user);

        // Auto-create a default Cash wallet for newly registered user
        Wallet defaultWallet = Wallet.builder()
                .userId(savedUser.getId())
                .name("Ví Tiền Mặt")
                .walletType(WalletType.CASH)
                .balance(BigDecimal.ZERO)
                .currency("VND")
                .isActive(true)
                .build();
        walletRepository.save(defaultWallet);

        RefreshToken refreshToken = refreshTokenService.createRefreshToken(savedUser.getId());
        String accessToken = tokenProvider.generateToken(savedUser);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken.getToken())
                .tokenType("Bearer")
                .userId(savedUser.getId())
                .username(savedUser.getUsername())
                .build();
    }

    @Override
    public AuthResponse login(AuthRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword())
        );

        User user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_CREDENTIALS));

        RefreshToken refreshToken = refreshTokenService.createRefreshToken(user.getId());
        String accessToken = tokenProvider.generateToken(user);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken.getToken())
                .tokenType("Bearer")
                .userId(user.getId())
                .username(user.getUsername())
                .build();
    }

    @Transactional
    @Override
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        RefreshToken newRefreshToken = refreshTokenService.rotateRefreshToken(request.getRefreshToken());

        User user = userRepository.findById(newRefreshToken.getUserId())
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));

        String newAccessToken = tokenProvider.generateToken(user);

        return AuthResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(newRefreshToken.getToken())
                .tokenType("Bearer")
                .userId(user.getId())
                .username(user.getUsername())
                .build();
    }

    @Transactional
    @Override
    public void logout(RefreshTokenRequest request) {
        refreshTokenService.revokeToken(request.getRefreshToken());
    }

    @Override
    public UserResponse getCurrentUser() {
        User user = SecurityUtils.getCurrentUser(userRepository);
        return UserResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .isGuest(user.isGuest())
                .build();
    }
}