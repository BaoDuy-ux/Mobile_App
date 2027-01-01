package com.example.agriculture_management.ui

import com.example.agriculture_management.data.local.dao.StockLotDetailRow
import java.time.LocalDate
import java.time.ZoneId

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
    val dayEndMillis = soldOn.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    var eligible = 0L
    var expired = 0L
    for (lot in lots) {
        if (lot.cropId != cropId || lot.availableGrams <= 0) continue
        // Match the receivedAt filter in findAvailableLotsFifo: a lot stocked after the sale day cannot be sold.
        if (lot.receivedAt >= dayEndMillis) continue
        // Match the inclusive ISO date comparison in findAvailableLotsFifo.
        if (lot.expiresOn == null || lot.expiresOn >= day) eligible += lot.availableGrams
        else expired += lot.availableGrams
    }
    return SaleAvailability(eligible, expired)
}
