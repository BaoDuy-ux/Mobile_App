package com.example.agriculture_management.feature.operations

import com.example.agriculture_management.data.repository.FarmRecordStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class FarmOperationsStatusAndLogKindTest {

    @Test
    fun normalizeFinancial_mapsLegacyAndCanonicalStatusesToErd() {
        assertEquals(FarmRecordStatus.POSTED, FarmRecordStatus.normalizeFinancial("POSTED"))
        assertEquals(FarmRecordStatus.POSTED, FarmRecordStatus.normalizeFinancial("COMPLETED"))
        assertEquals(FarmRecordStatus.POSTED, FarmRecordStatus.normalizeFinancial("PAID"))
        assertEquals(FarmRecordStatus.POSTED, FarmRecordStatus.normalizeFinancial(null))
        assertEquals(FarmRecordStatus.VOID, FarmRecordStatus.normalizeFinancial("VOID"))
        assertEquals(FarmRecordStatus.VOID, FarmRecordStatus.normalizeFinancial("VOIDED"))
    }

    @Test
    fun normalizeReminder_mapsLegacyAndCanonicalStatusesToErd() {
        assertEquals(FarmRecordStatus.PENDING, FarmRecordStatus.normalizeReminder("PENDING"))
        assertEquals(FarmRecordStatus.PENDING, FarmRecordStatus.normalizeReminder(null))
        assertEquals(FarmRecordStatus.DONE, FarmRecordStatus.normalizeReminder("DONE"))
        assertEquals(FarmRecordStatus.DONE, FarmRecordStatus.normalizeReminder("COMPLETED"))
        assertEquals(FarmRecordStatus.CANCELLED, FarmRecordStatus.normalizeReminder("CANCELLED"))
    }

    @Test
    fun activityTypeToFarmLogKind_matchesLogsScreenFilterConventions() {
        assertEquals(0, activityTypeToFarmLogKind("HARVEST"))
        assertEquals(3, activityTypeToFarmLogKind("WATER"))
        assertEquals(3, activityTypeToFarmLogKind("FERTILIZE"))
        assertEquals(3, activityTypeToFarmLogKind("CARE"))
        assertEquals(4, activityTypeToFarmLogKind("SPRAY"))
    }
}
