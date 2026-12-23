package com.sivi.wallet.controller;

import com.sivi.wallet.dto.bill.BillResponse;
import com.sivi.wallet.dto.bill.CreateBillRequest;
import com.sivi.wallet.dto.bill.DebtLedgerResponse;
import com.sivi.wallet.dto.common.ApiResponse;
import com.sivi.wallet.enums.BillStatus;
import com.sivi.wallet.service.BillService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/v1/bills")
@RequiredArgsConstructor
public class BillController {

    private final BillService billService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<BillResponse> createBill(@Valid @RequestBody CreateBillRequest request) {
        return ApiResponse.success("Tạo hóa đơn chia tiền thành công", billService.createBill(request));
    }


    @GetMapping
    public ApiResponse<List<BillResponse>> getMyBills(
            @RequestParam(required = false) BillStatus status,
            @RequestParam(required = false) Long groupId) {
        return ApiResponse.success("Lấy danh sách hóa đơn thành công", billService.getMyBills(status, groupId));
    }

    @GetMapping("/{id}")
    public ApiResponse<BillResponse> getBillById(@PathVariable Long id) {
        return ApiResponse.success("Lấy chi tiết hóa đơn thành công", billService.getBillById(id));
    }

    @GetMapping("/debts")
    public ApiResponse<DebtLedgerResponse> getDebts() {
        return ApiResponse.success("Lấy danh sách sổ nợ thành công", billService.getDebts());
    }

    @PostMapping("/settle/{billDetailId}")
    public ApiResponse<Void> settleDebt(
            @PathVariable Long billDetailId,
            @RequestParam(required = false) Long walletId) {
        billService.settleDebt(billDetailId, walletId);
        return ApiResponse.success("Xác nhận tất toán nợ thành công", null);
    }

    @PostMapping("/settle-all/{otherUserId}")
    public ApiResponse<Void> settleAllWithUser(
            @PathVariable Long otherUserId,
            @RequestParam(required = false) Long walletId) {
        billService.settleAllWithUser(otherUserId, walletId);
        return ApiResponse.success("Đã tất toán toàn bộ công nợ với người dùng này", null);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> cancelBill(@PathVariable Long id) {
        billService.cancelBill(id);
        return ApiResponse.success("Hủy hóa đơn thành công", null);
    }
}