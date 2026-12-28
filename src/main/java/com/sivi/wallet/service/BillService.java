package com.sivi.wallet.service;

import com.sivi.wallet.dto.bill.BillResponse;
import com.sivi.wallet.dto.bill.CreateBillRequest;
import com.sivi.wallet.dto.bill.DebtLedgerResponse;
import com.sivi.wallet.enums.BillStatus;

import java.util.List;

public interface BillService {
    BillResponse createBill(CreateBillRequest request);
    void cancelBill(Long id);
    DebtLedgerResponse getDebts();
    void settleDebt(Long billDetailId, Long walletId);
    List<BillResponse> getMyBills(BillStatus status, Long groupId);
    void settleAllWithUser(Long otherUserId, Long walletId);
    BillResponse getBillById(Long billId);

}
