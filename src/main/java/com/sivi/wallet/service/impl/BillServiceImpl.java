package com.sivi.wallet.service.impl;

import com.sivi.wallet.dto.bill.*;
import com.sivi.wallet.entity.*;
import com.sivi.wallet.enums.BillStatus;
import com.sivi.wallet.enums.DebtType;
import com.sivi.wallet.enums.TransactionType;
import com.sivi.wallet.exception.AppException;
import com.sivi.wallet.exception.ErrorCode;
import com.sivi.wallet.mapper.BillMapper;
import com.sivi.wallet.repository.*;
import com.sivi.wallet.service.BillService;
import com.sivi.wallet.service.helper.BillCancellationHelper;
import com.sivi.wallet.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BillServiceImpl implements BillService {

    private final BillRepository billRepository;
    private final BillDetailRepository billDetailRepository;
    private final WalletRepository walletRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final GroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final TransactionRepository transactionRepository;
    private final BillCancellationHelper billCancellationHelper;

    @Override
    @Transactional
    public BillResponse createBill(CreateBillRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);

        // 1. Determine Payer (Current user, existing user/guest, or new guest)
        Long finalPayerId = currentUserId;
        if (request.getPayerId() != null) {
            finalPayerId = request.getPayerId();
        } else if (request.getPayerName() != null && !request.getPayerName().isBlank()) {
            User guestPayer = userRepository.save(User.builder().fullName(request.getPayerName()).isGuest(true).createdByUserId(currentUserId).build());
            finalPayerId = guestPayer.getId();
        }
        boolean isCurrentUserPayer = finalPayerId.equals(currentUserId);

        // Check for wallet's availability (Only if current user is the one paying upfront)
        Wallet wallet = null;
        if (isCurrentUserPayer) {
            if (request.getWalletId() == null) {
                throw new AppException(ErrorCode.BAD_REQUEST); // "Vui lòng chọn ví thanh toán"
            }
            wallet = walletRepository.findByIdAndUserIdAndIsActiveTrue(request.getWalletId(), currentUserId)
                    .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));

            if (wallet.getBalance().compareTo(request.getTotalAmount()) < 0) {
                throw new AppException(ErrorCode.INSUFFICIENT_BALANCE);
            }
        }

        // Check category existence
        if (!categoryRepository.existsAccessibleCategory(request.getCategoryId(), currentUserId)) {
            throw new AppException(ErrorCode.CATEGORY_NOT_FOUND);
        }

        // Collect all bill participant IDs
        Set<Long> allUserIds = request.getItems().stream()
                .map(BillItemShareRequest::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        allUserIds.add(currentUserId);
        allUserIds.add(finalPayerId);

        // Group & user validity
        Group group = null;
        if (request.getGroupId() != null) {
            group = groupRepository.findById(request.getGroupId())
                    .orElseThrow(() -> new AppException(ErrorCode.GROUP_NOT_FOUND));

            if (groupMemberRepository.countMembersInGroup(request.getGroupId(), allUserIds) != allUserIds.size()) {
                throw new AppException(ErrorCode.MEMBER_NOT_IN_GROUP);
            }
        } else {
            if (userRepository.countByIdIn(allUserIds) != allUserIds.size()) {
                throw new AppException(ErrorCode.USER_NOT_FOUND);
            }
        }

        // Check if total share equal total amount
        BigDecimal totalShare = request.getItems().stream()
                .map(BillItemShareRequest::getAmountShare)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalShare.compareTo(request.getTotalAmount()) != 0) {
            throw new AppException(ErrorCode.BAD_REQUEST); // "Tổng tiền chia không khớp!"
        }

        // Set new balance for wallet & Create transaction (Only if current user is Payer)
        Long transactionId = null;
        if (isCurrentUserPayer) {
            wallet.setBalance(wallet.getBalance().subtract(request.getTotalAmount()));

            Transaction tx = Transaction.builder()
                    .walletId(wallet.getId())
                    .categoryId(request.getCategoryId())
                    .amount(request.getTotalAmount())
                    .type(TransactionType.EXPENSE)
                    .note("Thanh toán Bill: " + (request.getDescription() != null ? request.getDescription() : "Chia tiền"))
                    .sourceType(request.getSourceType())
                    .isDeleted(false)
                    .transactionDate(LocalDateTime.now())
                    .build();
            Transaction savedTx = transactionRepository.save(tx);
            transactionId = savedTx.getId();
        }

        // Create Bill
        Bill bill = BillMapper.toEntity(request, finalPayerId, transactionId);
        Bill savedBill = billRepository.save(bill);

        // Create Bill Details (Payer -> isPaid = true, paidAt = now)
        final Long resolvedPayerId = finalPayerId;
        List<BillDetail> billDetails = request.getItems().stream().map(item -> {
            Long memberUserId = item.getUserId();
            if (memberUserId == null) {
                User newGuest = userRepository.save(User.builder().fullName(item.getFullName()).createdByUserId(currentUserId).isGuest(true).build());
                memberUserId = newGuest.getId();
                allUserIds.add(memberUserId);
            }
            boolean isPaid = memberUserId.equals(resolvedPayerId);
            return BillMapper.toDetailEntity(savedBill.getId(), memberUserId, item.getAmountShare(), isPaid);
        }).toList();

        List<BillDetail> savedDetails = billDetailRepository.saveAll(billDetails);

        // Update Bill status if all members have paid
        boolean isAllPaid = savedDetails.stream().allMatch(BillDetail::getIsPaid);
        if (isAllPaid) {
            savedBill.setStatus(BillStatus.SETTLED);
        }

        // Responding
        Map<Long, User> userMap = userRepository.findAllById(allUserIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        List<BillDetailResponse> detailResponses = savedDetails.stream()
                .map(detail -> BillMapper.toDetailResponse(detail, userMap.get(detail.getUserId())))
                .toList();

        return BillMapper.toResponse(savedBill, detailResponses, group, userMap.get(finalPayerId));
    }

    // Get all bills involving current user (both as Payer and Participant) with optional filters
    @Override
    @Transactional(readOnly = true)
    public List<BillResponse> getMyBills(BillStatus status, Long groupId) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);
        List<Bill> bills = billRepository.findBillsInvolvingUser(currentUserId, status, groupId);

        if (bills.isEmpty()) {
            return List.of();
        }

        List<Long> billIds = bills.stream().map(Bill::getId).toList();
        Map<Long, List<BillDetail>> detailsByBillId = billDetailRepository.findByBillIdIn(billIds).stream()
                .collect(Collectors.groupingBy(BillDetail::getBillId));

        Set<Long> userIds = new HashSet<>();
        bills.forEach(b -> userIds.add(b.getPayerId()));
        detailsByBillId.values().forEach(list -> list.forEach(d -> userIds.add(d.getUserId())));

        Map<Long, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        Set<Long> groupIds = bills.stream().map(Bill::getGroupId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Group> groupMap = groupIds.isEmpty() ? Map.of()
                : groupRepository.findAllById(groupIds).stream()
                .collect(Collectors.toMap(Group::getId, g -> g));

        return bills.stream().map(bill -> {
            List<BillDetail> details = detailsByBillId.getOrDefault(bill.getId(), List.of());
            List<BillDetailResponse> detailResponses = details.stream()
                    .map(d -> BillMapper.toDetailResponse(d, userMap.get(d.getUserId())))
                    .toList();
            Group group = bill.getGroupId() != null ? groupMap.get(bill.getGroupId()) : null;
            User realPayer = userMap.get(bill.getPayerId());
            return BillMapper.toResponse(bill, detailResponses, group, realPayer);
        }).toList();
    }

    // Get full details of a single bill (Lazy-loaded when clicking a debt row)
    @Override
    @Transactional(readOnly = true)
    public BillResponse getBillById(Long billId) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);

        Bill bill = billRepository.findById(billId)
                .orElseThrow(() -> new AppException(ErrorCode.BILL_NOT_FOUND));

        boolean isInvolved = bill.getPayerId().equals(currentUserId)
                || billDetailRepository.existsByBillIdAndUserId(billId, currentUserId);
        if (!isInvolved) {
            throw new AppException(ErrorCode.BILL_NOT_FOUND);
        }

        List<BillDetail> details = billDetailRepository.findByBillId(billId);
        Set<Long> userIds = details.stream().map(BillDetail::getUserId).collect(Collectors.toSet());
        userIds.add(bill.getPayerId());

        Map<Long, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        List<BillDetailResponse> detailResponses = details.stream()
                .map(d -> BillMapper.toDetailResponse(d, userMap.get(d.getUserId())))
                .toList();

        Group group = bill.getGroupId() != null
                ? groupRepository.findById(bill.getGroupId()).orElse(null)
                : null;

        return BillMapper.toResponse(bill, detailResponses, group, userMap.get(bill.getPayerId()));
    }

    // Get Debt Ledger grouped by counterpart with 2-way netting (PENDING debts only)
    @Override
    @Transactional(readOnly = true)
    public DebtLedgerResponse getDebts() {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);

        // YOU_OWE
        List<BillDetail> youOweDetails = billDetailRepository.findByUserIdAndIsPaidFalse(currentUserId);
        Set<Long> youOweBillIds = youOweDetails.stream().map(BillDetail::getBillId).collect(Collectors.toSet());
        Map<Long, Bill> youOweBillsMap = youOweBillIds.isEmpty() ? Map.of()
                : billRepository.findAllById(youOweBillIds).stream()
                .filter(b -> b.getStatus() == BillStatus.PENDING)
                .collect(Collectors.toMap(Bill::getId, b -> b));

        // OWES_YOU
        List<Bill> myPayerBills = billRepository.findByPayerIdAndStatus(currentUserId, BillStatus.PENDING);
        List<Long> myBillIds = myPayerBills.stream().map(Bill::getId).toList();
        Map<Long, Bill> myBillsMap = myPayerBills.stream().collect(Collectors.toMap(Bill::getId, b -> b));

        List<BillDetail> oweYouDetails = myBillIds.isEmpty() ? List.of()
                : billDetailRepository.findByBillIdInAndIsPaidFalse(myBillIds).stream()
                .filter(d -> !d.getUserId().equals(currentUserId))
                .toList();

        // Batch fetch counterpart users
        Set<Long> otherUserIds = new HashSet<>();
        youOweBillsMap.values().forEach(b -> otherUserIds.add(b.getPayerId()));
        oweYouDetails.forEach(d -> otherUserIds.add(d.getUserId()));

        Map<Long, User> userMap = otherUserIds.isEmpty() ? Map.of()
                : userRepository.findAllById(otherUserIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        List<DebtItemResponse> allItems = new ArrayList<>();

        // Map YOU_OWE
        for (BillDetail detail : youOweDetails) {
            Bill bill = youOweBillsMap.get(detail.getBillId());
            if (bill != null && !bill.getPayerId().equals(currentUserId)) {
                User payer = userMap.get(bill.getPayerId());
                allItems.add(DebtItemResponse.builder()
                        .billDetailId(detail.getId())
                        .billId(bill.getId())
                        .description(bill.getDescription())
                        .otherUserId(bill.getPayerId())
                        .otherUserName(payer != null ? payer.getFullName() : "N/A")
                        .otherUserIsGuest(payer != null && payer.isGuest())
                        .amount(detail.getAmountShare())
                        .type(DebtType.YOU_OWE)
                        .createdAt(bill.getCreatedAt())
                        .build());
            }
        }

        // Map OWES_YOU
        for (BillDetail detail : oweYouDetails) {
            Bill bill = myBillsMap.get(detail.getBillId());
            User debtor = userMap.get(detail.getUserId());
            allItems.add(DebtItemResponse.builder()
                    .billDetailId(detail.getId())
                    .billId(detail.getBillId())
                    .description(bill != null ? bill.getDescription() : "Chia tiền")
                    .otherUserId(detail.getUserId())
                    .otherUserName(debtor != null ? debtor.getFullName() : "N/A")
                    .otherUserIsGuest(debtor != null && debtor.isGuest())
                    .amount(detail.getAmountShare())
                    .type(DebtType.OWES_YOU)
                    .createdAt(bill != null ? bill.getCreatedAt() : detail.getPaidAt())
                    .build());
        }

        // Group items by counterpart and perform 2-way netting
        Map<Long, List<DebtItemResponse>> groupedByUser = allItems.stream()
                .collect(Collectors.groupingBy(DebtItemResponse::getOtherUserId, LinkedHashMap::new, Collectors.toList()));

        List<CounterpartDebtResponse> counterparts = new ArrayList<>();
        for (Map.Entry<Long, List<DebtItemResponse>> entry : groupedByUser.entrySet()) {
            Long otherId = entry.getKey();
            List<DebtItemResponse> items = entry.getValue();
            User otherUser = userMap.get(otherId);

            BigDecimal grossYouOwe = items.stream()
                    .filter(i -> i.getType() == DebtType.YOU_OWE)
                    .map(DebtItemResponse::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            BigDecimal grossOwesYou = items.stream()
                    .filter(i -> i.getType() == DebtType.OWES_YOU)
                    .map(DebtItemResponse::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            BigDecimal netDiff = grossOwesYou.subtract(grossYouOwe);
            DebtType netType = netDiff.compareTo(BigDecimal.ZERO) >= 0 ? DebtType.OWES_YOU : DebtType.YOU_OWE;

            counterparts.add(CounterpartDebtResponse.builder()
                    .otherUserId(otherId)
                    .otherUserName(otherUser != null ? otherUser.getFullName() : "N/A")
                    .otherUserIsGuest(otherUser != null && otherUser.isGuest())
                    .netAmount(netDiff.abs())
                    .netType(netType)
                    .totalYouOwe(grossYouOwe)
                    .totalPersonOwesYou(grossOwesYou)
                    .pendingBillsCount(items.size())
                    .items(items)
                    .build());
        }

        // Sort counterparts with largest net amount first
        counterparts.sort((a, b) -> b.getNetAmount().compareTo(a.getNetAmount()));

        BigDecimal totalYouOwe = counterparts.stream()
                .filter(c -> c.getNetType() == DebtType.YOU_OWE)
                .map(CounterpartDebtResponse::getNetAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalOwedToYou = counterparts.stream()
                .filter(c -> c.getNetType() == DebtType.OWES_YOU)
                .map(CounterpartDebtResponse::getNetAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return DebtLedgerResponse.builder()
                .totalYouOwe(totalYouOwe)
                .totalOwedToYou(totalOwedToYou)
                .counterparts(counterparts)
                .build();
    }

    @Override
    @Transactional
    public void settleDebt(Long billDetailId, Long walletId) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);

        BillDetail detail = billDetailRepository.findById(billDetailId)
                .orElseThrow(() -> new AppException(ErrorCode.BILL_NOT_FOUND));

        if (Boolean.TRUE.equals(detail.getIsPaid())) {
            throw new AppException(ErrorCode.BAD_REQUEST); // Already paid
        }

        Bill bill = billRepository.findById(detail.getBillId())
                .orElseThrow(() -> new AppException(ErrorCode.BILL_NOT_FOUND));

        if (bill.getStatus() != BillStatus.PENDING) {
            throw new AppException(ErrorCode.BAD_REQUEST); // Cannot settle cancelled/settled bill
        }

        boolean isPayer = bill.getPayerId().equals(currentUserId);
        boolean isDebtor = detail.getUserId().equals(currentUserId);

        if (!isPayer && !isDebtor) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        Wallet wallet = (walletId != null)
                ? walletRepository.findByIdAndUserIdAndIsActiveTrue(walletId, currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND))
                : walletRepository.findFirstByUserIdAndIsActiveTrue(currentUserId)
                .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));

        if (isPayer) {
            wallet.setBalance(wallet.getBalance().add(detail.getAmountShare()));
        } else {
            if (wallet.getBalance().compareTo(detail.getAmountShare()) < 0) {
                throw new AppException(ErrorCode.INSUFFICIENT_BALANCE);
            }
            wallet.setBalance(wallet.getBalance().subtract(detail.getAmountShare()));
        }
        walletRepository.save(wallet);

        detail.setIsPaid(true);
        detail.setPaidAt(LocalDateTime.now());
        billDetailRepository.save(detail);

        boolean isAllPaid = billDetailRepository.findByBillId(bill.getId()).stream()
                .allMatch(BillDetail::getIsPaid);

        if (isAllPaid) {
            bill.setStatus(BillStatus.SETTLED);
            billRepository.save(bill);
        }
    }

    // Net-settle all PENDING debts between current user and a specific counterpart in 1 atomic click
    @Override
    @Transactional
    public void settleAllWithUser(Long otherUserId, Long walletId) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);
        if (currentUserId.equals(otherUserId)) {
            throw new AppException(ErrorCode.BAD_REQUEST);
        }

        List<BillDetail> allDetailsToSettle = new ArrayList<>();
        Set<Long> affectedBillIds = new HashSet<>();

        // 1. Collect YOU_OWE details
        List<BillDetail> myUnpaidDetails = billDetailRepository.findByUserIdAndIsPaidFalse(currentUserId);
        Set<Long> youOweBillIds = myUnpaidDetails.stream().map(BillDetail::getBillId).collect(Collectors.toSet());
        Map<Long, Bill> youOweBillsMap = youOweBillIds.isEmpty() ? Map.of()
                : billRepository.findAllById(youOweBillIds).stream()
                .filter(b -> b.getStatus() == BillStatus.PENDING && b.getPayerId().equals(otherUserId))
                .collect(Collectors.toMap(Bill::getId, b -> b));

        BigDecimal grossYouOwe = BigDecimal.ZERO;
        for (BillDetail detail : myUnpaidDetails) {
            if (youOweBillsMap.containsKey(detail.getBillId())) {
                grossYouOwe = grossYouOwe.add(detail.getAmountShare());
                allDetailsToSettle.add(detail);
                affectedBillIds.add(detail.getBillId());
            }
        }

        // 2. Collect OWES_YOU details
        List<Bill> myPayerBills = billRepository.findByPayerIdAndStatus(currentUserId, BillStatus.PENDING);
        List<Long> myBillIds = myPayerBills.stream().map(Bill::getId).toList();
        List<BillDetail> oweYouDetails = myBillIds.isEmpty() ? List.of()
                : billDetailRepository.findByBillIdInAndIsPaidFalse(myBillIds).stream()
                .filter(d -> d.getUserId().equals(otherUserId))
                .toList();

        BigDecimal grossOwesYou = BigDecimal.ZERO;
        for (BillDetail detail : oweYouDetails) {
            grossOwesYou = grossOwesYou.add(detail.getAmountShare());
            allDetailsToSettle.add(detail);
            affectedBillIds.add(detail.getBillId());
        }

        if (allDetailsToSettle.isEmpty()) {
            throw new AppException(ErrorCode.BAD_REQUEST);
        }

        // 3. Apply net wallet balance adjustment
        BigDecimal netDiff = grossOwesYou.subtract(grossYouOwe);
        if (netDiff.compareTo(BigDecimal.ZERO) != 0) {
            Wallet wallet = (walletId != null)
                    ? walletRepository.findByIdAndUserIdAndIsActiveTrue(walletId, currentUserId)
                    .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND))
                    : walletRepository.findFirstByUserIdAndIsActiveTrue(currentUserId)
                    .orElseThrow(() -> new AppException(ErrorCode.WALLET_NOT_FOUND));

            if (netDiff.compareTo(BigDecimal.ZERO) > 0) {
                wallet.setBalance(wallet.getBalance().add(netDiff));
            } else {
                BigDecimal amountToPay = netDiff.abs();
                if (wallet.getBalance().compareTo(amountToPay) < 0) {
                    throw new AppException(ErrorCode.INSUFFICIENT_BALANCE);
                }
                wallet.setBalance(wallet.getBalance().subtract(amountToPay));
            }
            walletRepository.save(wallet);
        }

        // 4. Mark all settled details as paid
        LocalDateTime now = LocalDateTime.now();
        for (BillDetail detail : allDetailsToSettle) {
            detail.setIsPaid(true);
            detail.setPaidAt(now);
        }
        billDetailRepository.saveAll(allDetailsToSettle);

        // 5. Update affected bills to SETTLED if no unpaid details remain
        List<Bill> affectedBills = billRepository.findAllById(affectedBillIds);
        for (Bill bill : affectedBills) {
            if (!billDetailRepository.existsByBillIdAndIsPaidFalse(bill.getId())) {
                bill.setStatus(BillStatus.SETTLED);
            }
        }
        billRepository.saveAll(affectedBills);
    }

    @Override
    @Transactional
    public void cancelBill(Long id) {
        Long currentUserId = SecurityUtils.getCurrentUserId(userRepository);
        Bill bill = billRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.BILL_NOT_FOUND));

        billCancellationHelper.cancelBill(bill, currentUserId);
    }
}