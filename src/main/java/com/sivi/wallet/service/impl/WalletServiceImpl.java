package com.sivi.wallet.service.impl;

import com.sivi.wallet.dto.wallet.*;
import com.sivi.wallet.entity.Transaction;
import com.sivi.wallet.entity.Wallet;
import com.sivi.wallet.enums.SourceType;
import com.sivi.wallet.enums.TransactionType;
import com.sivi.wallet.exception.AppException;
import com.sivi.wallet.exception.ErrorCode;
import com.sivi.wallet.mapper.WalletMapper;
import com.sivi.wallet.repository.TransactionRepository;
import com.sivi.wallet.repository.UserRepository;
import com.sivi.wallet.repository.WalletRepository;
import com.sivi.wallet.service.WalletService;
import com.sivi.wallet.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static com.sivi.wallet.exception.ErrorCode.*;

@Service
@RequiredArgsConstructor
public class WalletServiceImpl implements WalletService {
    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;

    @Override
    @Transactional(readOnly = true)
    public WalletListResponse getAllWallets() {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);
        List<Wallet> wallets = walletRepository.findByUserIdAndIsActiveTrue(currentUserId);
        BigDecimal sum = wallets.stream().map(Wallet::getBalance).reduce(BigDecimal.ZERO, BigDecimal::add);

        return WalletListResponse.builder().wallets(wallets.stream().map(WalletMapper::toResponse).toList()).totalBalance(sum).build();
    }

    @Override
    @Transactional
    public WalletResponse createWallet(WalletRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);
        Wallet wallet = WalletMapper.toEntity(request, currentUserId);
        Wallet savedWallet = walletRepository.save(wallet);
        return WalletMapper.toResponse(savedWallet);
    }

    @Override
    @Transactional
    public Void internalTransfer(WalletTransferRequest request) {
        // Block self transfer
        if (request.getFromWalletId().equals(request.getToWalletId())) {
            throw new AppException(ErrorCode.BAD_REQUEST);
        }

        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);

        Wallet fromWallet = walletRepository.findByIdAndUserIdAndIsActiveTrue(request.getFromWalletId(), currentUserId).orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));

        Wallet toWallet = walletRepository.findByIdAndUserIdAndIsActiveTrue(request.getToWalletId(), currentUserId).orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));

        // Check balance
        if (fromWallet.getBalance().compareTo(request.getAmount()) < 0) {
            throw new AppException(ErrorCode.INSUFFICIENT_BALANCE); // Số dư không đủ
        }

        // Update balance
        fromWallet.setBalance(fromWallet.getBalance().subtract(request.getAmount()));
        toWallet.setBalance(toWallet.getBalance().add(request.getAmount()));

        // @Transactional, Hibernate automatically save the changes
        return null;
    }

    @Override
    public Void deleteWallet(Long id) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);
        Wallet wallet = walletRepository.findByIdAndUserIdAndIsActiveTrue(id, currentUserId)
                .orElseThrow(() -> new AppException(WALLET_NOT_FOUND));

        if (walletRepository.countByUserIdAndIsActiveTrue(currentUserId) <= 1) {
            throw new AppException(BAD_REQUEST); //Need at least 1 wallet
        }
        wallet.setActive(false);
        walletRepository.save(wallet);
        return null;
    }

    @Override
    @Transactional
    public WalletResponse updateWallet(Long id, WalletUpdateRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);

        Wallet wallet = walletRepository.findByIdAndUserIdAndIsActiveTrue(id, currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));

        // 1. Update wallet metadata if provided
        if (request.getName() != null && !request.getName().isBlank()) {
            wallet.setName(request.getName().trim());
        }
        if (request.getType() != null) {
            wallet.setWalletType(request.getType());
        }

        // 2. Reconcile balance and log an ADJUSTMENT transaction if changed
        if (request.getBalance() != null) {
            BigDecimal oldBalance = wallet.getBalance();
            BigDecimal newBalance = request.getBalance();
            BigDecimal diff = newBalance.subtract(oldBalance);

            if (diff.compareTo(BigDecimal.ZERO) != 0) {
                wallet.setBalance(newBalance);

                String sign = diff.signum() > 0 ? "+" : "";
                String adjustmentNote = String.format(
                        "Điều chỉnh số dư (%s%s đ): %s đ → %s đ",
                        sign,
                        diff.toPlainString(),
                        oldBalance.toPlainString(),
                        newBalance.toPlainString()
                );

                Transaction adjustmentTx = Transaction.builder()
                        .walletId(wallet.getId())
                        .amount(diff.abs())
                        .type(TransactionType.ADJUSTMENT)
                        .note(adjustmentNote)
                        .sourceType(SourceType.MANUAL)
                        .isDeleted(false)
                        .transactionDate(LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")))
                        .build();
                transactionRepository.save(adjustmentTx);
            }
        }

        Wallet savedWallet = walletRepository.save(wallet);
        return WalletMapper.toResponse(savedWallet);
    }
}
