package com.sivi.wallet.dto.backup;

import lombok.*;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BackupImportSummaryResponse {
    private String batchId;
    private int importedTransactionsCount;
    private int importedDebtsCount;
    private int createdGuestsCount;
    private String archiveWalletName;
    private LocalDateTime importedAt;
}