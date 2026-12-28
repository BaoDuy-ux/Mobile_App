package com.example.agriculture_management.ui

import com.example.agriculture_management.data.local.dao.StockLotDetailRow
import java.time.LocalDate

internal data class SaleAvailability(val eligibleGrams: Long, val expiredGrams: Long) {
    // The sale form accepts whole kg. Round down only after adding the lots.
    val wholeKg get() = eligibleGrams / 1000L
    fun kg(grams: Long) = java.math.BigDecimal.valueOf(grams, 3)
        .stripTrailingZeros().toPlainString().replace('.', ',')
}

internal fun saleAvailability(
    lots: List<StockLotDetailRow>, cropId: String?, soldOn: LocalDate
): SaleAvailability {
    val day = soldOn.toString()
    var eligible = 0L
    var expired = 0L
    for (lot in lots) {
        if (lot.cropId != cropId || lot.availableGrams <= 0) continue
        // Match the inclusive ISO date comparison in findAvailableLotsFifo.
        if (lot.expiresOn == null || lot.expiresOn >= day) eligible += lot.availableGrams
        else expired += lot.availableGrams
    }
    return SaleAvailability(eligible, expired)
}
