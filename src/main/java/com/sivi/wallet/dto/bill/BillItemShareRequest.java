package com.sivi.wallet.dto.bill;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class BillItemShareRequest {

    private Long userId;

    private String fullName; // Use when user id is null

    @NotNull(message = "Số tiền chia không được để trống")
    @Positive(message = "Số tiền chia phải lớn hơn 0")
    private BigDecimal amountShare;

    @AssertTrue(message = "Phải cung cấp userId hoặc fullName cho người tham gia")
    public boolean isValidParticipant() {
        return userId != null || (fullName != null && !fullName.trim().isEmpty());
    }
}