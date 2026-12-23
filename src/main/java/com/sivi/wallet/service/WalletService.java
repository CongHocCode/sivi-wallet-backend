package com.sivi.wallet.service;

import com.sivi.wallet.dto.wallet.*;

public interface WalletService {
    WalletListResponse getAllWallets();
    WalletResponse createWallet(WalletRequest request);
    Void internalTransfer(WalletTransferRequest request);
    Void deleteWallet(Long id);
    WalletResponse updateWallet(Long id, WalletUpdateRequest request);
}
