package com.sivi.wallet.dto.backup;

import com.sivi.wallet.enums.SourceType;
import com.sivi.wallet.enums.TransactionType;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BackupTransactionDto {
    private BigDecimal amount;
    private TransactionType type;
    private String categoryName;
    private String walletName;
    private String note;
    private SourceType sourceType;
    private LocalDateTime transactionDate;
}