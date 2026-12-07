package com.example.agriculture_management.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FarmStateUnitTest {

    private lateinit var context: Context
    private val prefName = "green_farm_unit_test_prefs"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun freshState_seedsDefaultDemoDataAndReturnsFalseWhenNoBackupExists() {
        val state = FarmState(context, prefName)
        assertEquals(3, state.lands.size)
        assertEquals(5, state.logs.size)
        assertEquals(4, state.products.size)
        assertEquals(4, state.reminders.size)
        assertFalse(state.restore())
    }

    @Test
    fun saveBackupAndRestore_persistsAcrossInstances() {
        val state = FarmState(context, prefName)
        state.lands.add(Land(id = "custom-1", name = "Vườn kiểm thử", area = 500))
        state.name = "Trần Minh"
        state.notifications = false
        state.save()
        state.backup()

        assertTrue(state.backupDate.isNotBlank())

        // Mutate and save without backing up again
        state.lands.removeAt(state.lands.lastIndex)
        state.save()
        assertEquals(3, FarmState(context, prefName).lands.size)

        // Restore must bring back the backed-up land
        assertTrue(state.restore())
        val reloaded = FarmState(context, prefName)
        assertEquals(4, reloaded.lands.size)
        assertEquals("Vườn kiểm thử", reloaded.lands.last().name)
        assertEquals("Trần Minh", reloaded.name)
        assertFalse(reloaded.notifications)
    }
}
