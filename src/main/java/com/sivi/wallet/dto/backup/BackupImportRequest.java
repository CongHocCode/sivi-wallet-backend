package com.sivi.wallet.dto.backup;

import lombok.Data;
import java.util.List;

@Data
public class BackupImportRequest {
    private boolean importTransactions = true;
    private boolean importDebts = true;
    private List<BackupTransactionDto> transactions;
    private List<BackupDebtDto> debts;
}