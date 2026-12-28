package com.sivi.wallet.dto.bill;

import com.sivi.wallet.enums.DebtType;
import lombok.*;
import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CounterpartDebtResponse {
    private Long otherUserId;
    private String otherUserName;
    private Boolean otherUserIsGuest;
    private BigDecimal netAmount;           // Net balance after 2-way offsetting
    private DebtType netType;               // YOU_OWE or OWES_YOU
    private BigDecimal totalYouOwe;         // Gross amount you owe this person
    private BigDecimal totalPersonOwesYou;  // Gross amount this person owes you
    private int pendingBillsCount;
    private List<DebtItemResponse> items;   // Individual PENDING debt items
}