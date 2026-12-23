package com.sivi.wallet.dto.backup;

import com.sivi.wallet.enums.BillStatus;
import com.sivi.wallet.enums.DebtType;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BackupDebtDto {
    private String description;
    private String counterpartName;
    private String counterpartUsername;
    private boolean counterpartIsGuest;
    private BigDecimal amount;
    private DebtType type;     // YOU_OWE or OWES_YOU
    private BillStatus status; // PENDING or SETTLED
    private LocalDateTime date;
}