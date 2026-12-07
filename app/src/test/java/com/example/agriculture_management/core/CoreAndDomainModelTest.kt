package com.example.agriculture_management.core

import com.example.agriculture_management.data.local.CropInventoryBalanceRow
import com.example.agriculture_management.data.local.FarmReportSummary
import com.example.agriculture_management.domain.command.CreateFarm
import com.example.agriculture_management.domain.model.Money
import com.example.agriculture_management.domain.policy.FarmPolicy
import com.example.agriculture_management.ui.number
import com.example.agriculture_management.ui.plantingArea
import com.example.agriculture_management.ui.plantingDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreAndDomainModelTest {

    @Test
    fun entityId_acceptsNonBlankAndGeneratesPrefixedIds() {
        val explicit = EntityId("farm_123")
        assertEquals("farm_123", explicit.value)

        val generated = EntityId.new("plot")
        assertTrue(generated.value.startsWith("plot_"))
        assertTrue(generated.value.length > "plot_".length)
    }

    @Test(expected = IllegalArgumentException::class)
    fun entityId_rejectsBlankValue() {
        EntityId("   ")
    }

    @Test
    fun validation_collectsMultipleReasonsAndOutcomeGetOrNullWorks() {
        val ok = Validation.check {
            requireNotBlank("name", "Vườn sau nhà")
            requireMaxLength("name", "Vườn sau nhà", 80)
        }
        assertTrue(ok is Outcome.Ok)
        assertEquals(Unit, ok.getOrNull())

        val rejected = Validation.check {
            requireNotBlank("name", "  ")
            requireMaxLength("note", "a".repeat(25), 10)
        }
        assertTrue(rejected is Outcome.Rejected)
        assertNull(rejected.getOrNull())
        val reasons = (rejected as Outcome.Rejected).reasons
        assertEquals(2, reasons.size)
        assertTrue(reasons[0].contains("name"))
        assertTrue(reasons[1].contains("note"))
    }

    @Test
    fun money_formatsAndAddsMatchingCurrency() {
        val a = Money(150_000L)
        val b = Money(50_000L)
        assertEquals("150000 VND", a.display())
        assertEquals("-25000 VND", Money(-25_000L).display())
        assertEquals("0 VND", Money(0L).display())
        assertEquals(Money(200_000L), a + b)
    }

    @Test(expected = IllegalArgumentException::class)
    fun money_rejectsAddingDifferentCurrencies() {
        Money(100L, "VND") + Money(10L, "USD")
    }

    @Test(expected = IllegalArgumentException::class)
    fun money_rejectsBlankCurrency() {
        Money(100L, " ")
    }

    @Test
    fun farmPolicy_validatesCreateCommandAndMoneyRecordability() {
        assertTrue(FarmPolicy.validateCreate(CreateFarm("Nông trại A", "2 sào")) is Outcome.Ok)
        assertTrue(FarmPolicy.validateCreate(CreateFarm(" ", "ok")) is Outcome.Rejected)
        assertTrue(FarmPolicy.validateCreate(CreateFarm("a".repeat(81), "ok")) is Outcome.Rejected)
        assertTrue(FarmPolicy.validateCreate(CreateFarm("Valid", "b".repeat(201))) is Outcome.Rejected)

        assertFalse(FarmPolicy.canRecord(Money(0L)))
        assertTrue(FarmPolicy.canRecord(Money(1_000L)))
        assertTrue(FarmPolicy.canRecord(Money(-1_000L)))
    }

    @Test
    fun reportSummaryAndInventoryRow_computeDerivedFieldsAccurately() {
        val inventory = CropInventoryBalanceRow(cropId = "c1", cropName = "Rau cải", totalGrams = 35_750L)
        assertEquals(35, inventory.totalKg)

        val summary = FarmReportSummary(
            totalRevenueVnd = 1_250_000L,
            totalExpenseVnd = 450_000L,
            totalHarvestGrams = 132_500L
        )
        assertEquals(800_000L, summary.netProfitVnd)
        assertEquals(132.5, summary.totalHarvestKg, 0.0001)
    }

    @Test
    fun uiFormatters_formatPlantingDateAreaAndVietnameseIntegers() {
        assertEquals("04/10/2026", plantingDate("2026-10-04"))
        assertEquals("invalid-date", plantingDate("invalid-date"))

        assertEquals("200", plantingArea(20_000L))
        assertEquals("20,5", plantingArea(2_050L))
        assertEquals("200,75", plantingArea(20_075L))
        assertEquals("0", plantingArea(0L))

        val formatted = number(1_250_000)
        assertTrue(formatted.contains("1") && formatted.contains("250") && formatted.contains("000"))
    }
}
