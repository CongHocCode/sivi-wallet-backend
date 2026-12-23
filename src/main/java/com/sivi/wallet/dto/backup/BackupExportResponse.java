package com.sivi.wallet.dto.backup;

import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BackupExportResponse {
    private String version;
    private LocalDateTime exportedAt;
    private LocalDate rangeStart;
    private LocalDate rangeEnd;
    private int transactionsCount;
    private int debtsCount;
    private List<BackupTransactionDto> transactions;
    private List<BackupDebtDto> debts;
}