package com.sivi.wallet.dto.wallet;

import com.sivi.wallet.enums.WalletType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.Data;
import java.math.BigDecimal;

@Data
public class WalletUpdateRequest {

    @Size(max = 50, message = "Tên ví không được vượt quá 50 ký tự")
    private String name;

    private WalletType type;

    @DecimalMin(value = "0.0", message = "Số dư ví không được là số âm")
    private BigDecimal balance;
}