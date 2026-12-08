package com.sivi.wallet.service.helper;

import com.sivi.wallet.entity.Bill;
import com.sivi.wallet.entity.Transaction;
import com.sivi.wallet.enums.BillStatus;
import com.sivi.wallet.exception.AppException;
import com.sivi.wallet.exception.ErrorCode;
import com.sivi.wallet.repository.BillDetailRepository;
import com.sivi.wallet.repository.BillRepository;
import com.sivi.wallet.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BillCancellationHelper {
    private final BillRepository billRepository;
    private final BillDetailRepository billDetailRepository;
    private final TransactionRepository transactionRepository;
    private final TransactionLedgerHelper transactionLedgerHelper;

    @Transactional
    public void cancelBill(Bill bill, Long currentUserId) {
        if(!bill.getPayerId().equals(currentUserId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED); //Only payer is allowed to cancel bill
        }

        if (!bill.getStatus().equals(BillStatus.PENDING)) {
            throw new AppException(ErrorCode.BAD_REQUEST);
        }

        if(billDetailRepository.existsByBillIdAndUserIdNotAndIsPaidTrue(bill.getId(), currentUserId)) { // Stop cancellation if someone other than the payer has already made a payment
            throw new AppException(ErrorCode.BILL_ALREADY_HAS_PAYMENTS);
        }

        if (bill.getTransactionId() != null) { // Null if the bill was paid by another user (not the current user)
            Transaction tx = transactionRepository.findById(bill.getTransactionId())
                    .orElseThrow(() -> new AppException(ErrorCode.BAD_REQUEST));
            transactionLedgerHelper.deleteTransaction(tx, currentUserId);
        }

        bill.setStatus(BillStatus.CANCELLED);
        billRepository.save(bill);
    }
}
