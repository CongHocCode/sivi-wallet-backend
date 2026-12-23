package com.sivi.wallet.service;

import com.sivi.wallet.dto.backup.BackupExportResponse;
import com.sivi.wallet.dto.backup.BackupImportRequest;
import com.sivi.wallet.dto.backup.BackupImportSummaryResponse;
import java.time.LocalDate;

public interface BackupService {
    BackupExportResponse exportBackup(boolean includeTransactions, boolean includeDebts, LocalDate startDate, LocalDate endDate);
    BackupImportSummaryResponse importBackup(BackupImportRequest request);
    void revertImportBatch(String batchId);
}