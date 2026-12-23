package com.sivi.wallet.controller;

import com.sivi.wallet.dto.backup.BackupExportResponse;
import com.sivi.wallet.dto.backup.BackupImportRequest;
import com.sivi.wallet.dto.backup.BackupImportSummaryResponse;
import com.sivi.wallet.dto.common.ApiResponse;
import com.sivi.wallet.service.BackupService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/v1/backup")
@RequiredArgsConstructor
public class BackupController {

    private final BackupService backupService;

    // 1. Export Backup JSON
    @GetMapping("/export")
    public ApiResponse<BackupExportResponse> exportBackup(
            @RequestParam(defaultValue = "true") boolean includeTransactions,
            @RequestParam(defaultValue = "true") boolean includeDebts,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        BackupExportResponse response = backupService.exportBackup(includeTransactions, includeDebts, startDate, endDate);
        return ApiResponse.success("Xuất dữ liệu sao lưu thành công", response);
    }

    // 2. Import Backup JSON
    @PostMapping("/import")
    public ApiResponse<BackupImportSummaryResponse> importBackup(@RequestBody BackupImportRequest request) {
        BackupImportSummaryResponse response = backupService.importBackup(request);
        return ApiResponse.success("Nạp dữ liệu sao lưu thành công", response);
    }

    // 3. Undo / Revert Import Batch
    @DeleteMapping("/batches/{batchId}")
    public ApiResponse<Void> revertBatch(@PathVariable String batchId) {
        backupService.revertImportBatch(batchId);
        return ApiResponse.success("Đã hoàn tác toàn bộ dữ liệu của đợt nhập sao lưu!", null);
    }
}