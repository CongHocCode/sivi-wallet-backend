package com.sivi.wallet.service.helper;

import com.sivi.wallet.entity.Transaction;
import com.sivi.wallet.entity.Wallet;
import com.sivi.wallet.enums.TransactionType;
import com.sivi.wallet.exception.AppException;
import com.sivi.wallet.exception.ErrorCode;
import com.sivi.wallet.repository.TransactionRepository;
import com.sivi.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TransactionLedgerHelper {
    private final TransactionRepository txRepository;
    private final WalletRepository walletRepository;

    @Transactional
    public void deleteTransaction(Transaction tx, Long currentUserId) {
        Wallet wallet = walletRepository.findByIdAndUserIdAndIsActiveTrue(tx.getWalletId(), currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));

        // Refund:
        if (tx.getType() == TransactionType.EXPENSE) {
            wallet.setBalance(wallet.getBalance().add(tx.getAmount()));
        } else if (tx.getType() == TransactionType.INCOME) {
            wallet.setBalance(wallet.getBalance().subtract(tx.getAmount()));
        }

        tx.setIsDeleted(true); // Soft delete
        txRepository.save(tx);
        walletRepository.save(wallet);
    }

}
