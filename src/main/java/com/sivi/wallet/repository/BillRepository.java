package com.sivi.wallet.repository;

import com.sivi.wallet.entity.Bill;
import com.sivi.wallet.enums.BillStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BillRepository extends JpaRepository<Bill, Long> {
    List<Bill> findByGroupId(Long groupId);
    List<Bill> findByPayerId(Long payerId);
    List<Bill> findByPayerIdAndStatus(Long payerId, BillStatus status);
    Optional<Bill> findByTransactionId(Long transactionId);
    List<Bill> findByImportBatchId(String importBatchId);
    @Query("SELECT DISTINCT b FROM Bill b " +
            "LEFT JOIN BillDetail bd ON b.id = bd.billId " +
            "WHERE (b.payerId = :userId OR bd.userId = :userId) " +
            "AND (:status IS NULL OR b.status = :status) " +
            "AND (:groupId IS NULL OR b.groupId = :groupId) " +
            "ORDER BY b.createdAt DESC")
    List<Bill> findBillsInvolvingUser(
            @Param("userId") Long userId,
            @Param("status") BillStatus status,
            @Param("groupId") Long groupId
    );
}