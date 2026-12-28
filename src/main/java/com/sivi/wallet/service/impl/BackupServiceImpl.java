package com.sivi.wallet.service.impl;

import com.sivi.wallet.dto.backup.*;
import com.sivi.wallet.dto.bill.DebtItemResponse;
import com.sivi.wallet.dto.bill.DebtLedgerResponse;
import com.sivi.wallet.entity.*;
import com.sivi.wallet.enums.*;
import com.sivi.wallet.exception.AppException;
import com.sivi.wallet.exception.ErrorCode;
import com.sivi.wallet.repository.*;
import com.sivi.wallet.service.BackupService;
import com.sivi.wallet.service.BillService;
import com.sivi.wallet.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BackupServiceImpl implements BackupService {

    private static final String ARCHIVE_WALLET_NAME = "Lưu trữ (Sao lưu)";

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionRepository transactionRepository;
    private final BillRepository billRepository;
    private final BillDetailRepository billDetailRepository;
    private final BillService billService;

    // =========================================================================
    // 1. EXPORT BACKUP
    // =========================================================================
    @Override
    @Transactional(readOnly = true)
    public BackupExportResponse exportBackup(boolean includeTransactions, boolean includeDebts, LocalDate startDate, LocalDate endDate) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);

        LocalDateTime startDateTime = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDateTime = endDate != null ? endDate.atTime(LocalTime.MAX) : null;

        List<BackupTransactionDto> txDtos = new ArrayList<>();
        if (includeTransactions) {
            List<Transaction> transactions = transactionRepository.findTransactionsForBackup(currentUserId, startDateTime, endDateTime);

            Map<Long, String> walletNameMap = walletRepository.findByUserIdAndIsActiveTrue(currentUserId)
                    .stream().collect(Collectors.toMap(Wallet::getId, Wallet::getName, (a, b) -> a));

            Map<Long, String> categoryNameMap = categoryRepository.findByUserIdOrUserIdIsNullAndIsActiveTrue(currentUserId)
                    .stream().collect(Collectors.toMap(Category::getId, Category::getName, (a, b) -> a));

            for (Transaction tx : transactions) {
                txDtos.add(BackupTransactionDto.builder()
                        .amount(tx.getAmount())
                        .type(tx.getType())
                        .categoryName(categoryNameMap.getOrDefault(tx.getCategoryId(), "Khác"))
                        .walletName(walletNameMap.getOrDefault(tx.getWalletId(), "Ví Tiền Mặt"))
                        .note(tx.getNote())
                        .sourceType(tx.getSourceType())
                        .transactionDate(tx.getTransactionDate())
                        .build());
            }
        }

        List<BackupDebtDto> debtDtos = new ArrayList<>();
        if (includeDebts) {
            // Re-use existing getDebts logic for PENDING debts
            DebtLedgerResponse pendingLedger = billService.getDebts();
            List<DebtItemResponse> allPendingItems = pendingLedger.getCounterparts().stream()
                    .flatMap(c -> c.getItems().stream())
                    .toList();
            for (DebtItemResponse d : allPendingItems) {
                LocalDateTime debtDate = d.getCreatedAt() != null ? d.getCreatedAt() : LocalDateTime.now();
                if ((startDateTime == null || !debtDate.isBefore(startDateTime)) &&
                        (endDateTime == null || !debtDate.isAfter(endDateTime))) {
                    debtDtos.add(BackupDebtDto.builder()
                            .description(d.getDescription())
                            .counterpartName(d.getOtherUserName())
                            .counterpartIsGuest(d.getOtherUserIsGuest())
                            .amount(d.getAmount())
                            .type(d.getType())
                            .status(BillStatus.PENDING)
                            .date(debtDate)
                            .build());
                }
            }

            // Also query SETTLED bills involving user
            List<Bill> settledBills = billRepository.findByPayerIdAndStatus(currentUserId, BillStatus.SETTLED);
            for (Bill b : settledBills) {
                if ((startDateTime == null || !b.getCreatedAt().isBefore(startDateTime)) &&
                        (endDateTime == null || !b.getCreatedAt().isAfter(endDateTime))) {
                    List<BillDetail> details = billDetailRepository.findByBillId(b.getId());
                    for (BillDetail dt : details) {
                        if (!dt.getUserId().equals(currentUserId)) {
                            User debtor = userRepository.findById(dt.getUserId()).orElse(null);
                            debtDtos.add(BackupDebtDto.builder()
                                    .description(b.getDescription() != null ? b.getDescription() : "Hóa đơn chia tiền")
                                    .counterpartName(debtor != null ? debtor.getFullName() : "N/A")
                                    .counterpartUsername(debtor != null ? debtor.getUsername() : null)
                                    .counterpartIsGuest(debtor != null && debtor.isGuest())
                                    .amount(dt.getAmountShare())
                                    .type(DebtType.OWES_YOU)
                                    .status(BillStatus.SETTLED)
                                    .date(dt.getPaidAt() != null ? dt.getPaidAt() : b.getCreatedAt())
                                    .build());
                        }
                    }
                }
            }
        }

        return BackupExportResponse.builder()
                .version("1.0")
                .exportedAt(LocalDateTime.now())
                .rangeStart(startDate)
                .rangeEnd(endDate)
                .transactionsCount(txDtos.size())
                .debtsCount(debtDtos.size())
                .transactions(txDtos)
                .debts(debtDtos)
                .build();
    }

    // =========================================================================
    // 2. IMPORT BACKUP (WITH BATCH ID & ARCHIVE WALLET PATTERN)
    // =========================================================================
    @Override
    @Transactional
    public BackupImportSummaryResponse importBackup(BackupImportRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);
        String batchId = UUID.randomUUID().toString();
        log.info("Starting backup import with batchId: {} for userId: {}", batchId, currentUserId);

        int importedTxCount = 0;
        int importedDebtCount = 0;
        int createdGuestCount = 0;

        // 1. IMPORT TRANSACTIONS INTO ARCHIVE WALLET (ZERO BALANCE IMPACT ON ACTIVE WALLETS)
        if (request.isImportTransactions() && request.getTransactions() != null && !request.getTransactions().isEmpty()) {
            Wallet archiveWallet = walletRepository.findByUserIdAndName(currentUserId, ARCHIVE_WALLET_NAME)
                    .orElseGet(() -> walletRepository.save(Wallet.builder()
                            .userId(currentUserId)
                            .name(ARCHIVE_WALLET_NAME)
                            .walletType(WalletType.CASH)
                            .balance(BigDecimal.ZERO)
                            .currency("VND")
                            .isActive(false) // Hidden from active wallet lists & total net worth
                            .build()));

            List<Category> accessibleCategories = categoryRepository.findByUserIdOrUserIdIsNullAndIsActiveTrue(currentUserId);
            Map<String, Long> categoryMap = accessibleCategories.stream()
                    .collect(Collectors.toMap(c -> c.getName().toLowerCase(), Category::getId, (a, b) -> a));

            Long defaultExpenseCatId = accessibleCategories.stream()
                    .filter(c -> c.getType() == CategoryType.EXPENSE)
                    .map(Category::getId).findFirst().orElse(1L);

            List<Transaction> txList = new ArrayList<>();
            for (BackupTransactionDto dto : request.getTransactions()) {
                String catName = dto.getCategoryName() != null ? dto.getCategoryName().toLowerCase() : "";
                Long catId = categoryMap.getOrDefault(catName, defaultExpenseCatId);

                String notePrefix = (dto.getWalletName() != null && !dto.getWalletName().isBlank())
                        ? "[" + dto.getWalletName() + "] " : "";
                String finalNote = notePrefix + (dto.getNote() != null ? dto.getNote() : "");

                txList.add(Transaction.builder()
                        .walletId(archiveWallet.getId())
                        .categoryId(catId)
                        .amount(dto.getAmount() != null ? dto.getAmount() : BigDecimal.ZERO)
                        .type(dto.getType() != null ? dto.getType() : TransactionType.EXPENSE)
                        .note(finalNote)
                        .sourceType(dto.getSourceType() != null ? dto.getSourceType() : SourceType.MANUAL)
                        .isDeleted(false)
                        .transactionDate(dto.getTransactionDate() != null ? dto.getTransactionDate() : LocalDateTime.now())
                        .importBatchId(batchId) // Tagged for undo
                        .build());
            }

            transactionRepository.saveAll(txList);
            importedTxCount = txList.size();
        }

        // 2. IMPORT DEBTS AS INDEPENDENT BACKUP GUESTS (ZERO CROSS-ACCOUNT POLLUTION)
        if (request.isImportDebts() && request.getDebts() != null && !request.getDebts().isEmpty()) {
            Map<String, User> guestCache = new HashMap<>();

            for (BackupDebtDto debtDto : request.getDebts()) {
                String counterpartKey = (debtDto.getCounterpartName() != null ? debtDto.getCounterpartName().trim() : "Khách")
                        + (debtDto.getCounterpartUsername() != null ? " @" + debtDto.getCounterpartUsername().trim() : "");

                User guest = guestCache.get(counterpartKey);
                if (guest == null) {
                    String guestFullName = counterpartKey + " [Sao lưu]";
                    guest = userRepository.save(User.builder()
                            .fullName(guestFullName)
                            .isGuest(true)
                            .createdByUserId(currentUserId)
                            .build());
                    guestCache.put(counterpartKey, guest);
                    createdGuestCount++;
                }

                boolean isOwesYou = debtDto.getType() == DebtType.OWES_YOU;
                Long payerId = isOwesYou ? currentUserId : guest.getId();
                Long debtorId = isOwesYou ? guest.getId() : currentUserId;
                boolean isPaid = debtDto.getStatus() == BillStatus.SETTLED;

                Bill bill = billRepository.save(Bill.builder()
                        .payerId(payerId)
                        .groupId(null)
                        .transactionId(null) // Null transaction: no wallet deduction!
                        .totalAmount(debtDto.getAmount())
                        .description(debtDto.getDescription() != null ? debtDto.getDescription() : "Khoản nợ [Sao lưu]")
                        .status(debtDto.getStatus() != null ? debtDto.getStatus() : BillStatus.PENDING)
                        .importBatchId(batchId) // Tagged for undo
                        .build());

                billDetailRepository.save(BillDetail.builder()
                        .billId(bill.getId())
                        .userId(debtorId)
                        .amountShare(debtDto.getAmount())
                        .isPaid(isPaid)
                        .paidAt(isPaid ? (debtDto.getDate() != null ? debtDto.getDate() : LocalDateTime.now()) : null)
                        .build());

                importedDebtCount++;
            }
        }

        return BackupImportSummaryResponse.builder()
                .batchId(batchId)
                .importedTransactionsCount(importedTxCount)
                .importedDebtsCount(importedDebtCount)
                .createdGuestsCount(createdGuestCount)
                .archiveWalletName(ARCHIVE_WALLET_NAME)
                .importedAt(LocalDateTime.now())
                .build();
    }

    // =========================================================================
    // 3. REVERT / UNDO IMPORT BATCH
    // =========================================================================
    @Override
    @Transactional
    public void revertImportBatch(String batchId) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);
        log.warn("Reverting import batch: {} for user: {}", batchId, currentUserId);

        //HARD DELETE TRANSACTION AND BILL
        List<Transaction> txs = transactionRepository.findByImportBatchId(batchId);
        transactionRepository.deleteAll(txs);

        // Delete bill details before deleting bill (FK constraint)
        List<Bill> bills = billRepository.findByImportBatchId(batchId);
        for (Bill b : bills) {
            List<BillDetail> details = billDetailRepository.findByBillId(b.getId());
            billDetailRepository.deleteAll(details);
        }
        billRepository.deleteAll(bills);

        log.info("Completely wiped batch {}: {} txs, {} bills deleted", batchId, txs.size(), bills.size());
    }
}