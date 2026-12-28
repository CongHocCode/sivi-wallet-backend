package com.sivi.wallet.dto.bill;

import lombok.*;
import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DebtLedgerResponse {
    private BigDecimal totalYouOwe;                    // Sum of net amounts you owe
    private BigDecimal totalOwedToYou;                 // Sum of net amounts owed to you
    private List<CounterpartDebtResponse> counterparts; // Grouped and netted by counterpart
}