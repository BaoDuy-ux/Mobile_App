package com.example.agriculture_management.recovery

import com.example.agriculture_management.platform.crypto.DummyChecksum
import com.example.agriculture_management.platform.file.InMemoryAppFileStore
import com.example.agriculture_management.recovery.backup.BackupJob
import com.example.agriculture_management.recovery.generation.BackupGeneration
import com.example.agriculture_management.recovery.journal.JournalEntry
import com.example.agriculture_management.recovery.journal.RecoveryJournal
import com.example.agriculture_management.recovery.restore.RestoreJob
import com.example.agriculture_management.recovery.session.InMemoryRecoverySessionFactory
import com.example.agriculture_management.recovery.session.RecoveryPhase
import com.example.agriculture_management.recovery.session.RecoverySession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecoveryAndPlatformTest {

    @Test
    fun inMemoryAppFileStore_writesReadsAndOverwrites() {
        val store = InMemoryAppFileStore()
        assertNull(store.read("missing.json"))

        store.write("backups/test.json", "{\"v\":1}")
        assertEquals("{\"v\":1}", store.read("backups/test.json"))

        store.write("backups/test.json", "{\"v\":2}")
        assertEquals("{\"v\":2}", store.read("backups/test.json"))
    }

    @Test
    fun backupJob_createsGenerationAndPersistsManifest() {
        val store = InMemoryAppFileStore()
        val job = BackupJob(store)

        val generation = job.run(nowEpochMs = 1_700_000_000_000L)
        assertEquals(1_700_000_000_000L, generation.number)
        assertEquals("backups/gen_1700000000000", generation.manifestPath)
        assertEquals("manifest-placeholder", store.read(generation.manifestPath))
    }

    @Test
    fun restoreJob_commitsPreparedSessionAndGuardsLeasedDb() {
        val restore = RestoreJob()
        val generation = BackupGeneration(1L, 1_000L, "backups/gen_1")
        val session = InMemoryRecoverySessionFactory().open("manual")
        assertEquals(RecoveryPhase.PREPARE, session.phase)

        val committed = restore.apply(generation, session)
        assertEquals(RecoveryPhase.COMMITTED, committed.phase)

        // Release DB allowed when COMMITTED or PREPARE
        restore.releaseDb(session)
        restore.releaseDb(committed)
    }

    @Test(expected = IllegalArgumentException::class)
    fun restoreJob_rejectsReapplyAfterCommitted() {
        val restore = RestoreJob()
        val generation = BackupGeneration(2L, 2_000L, "backups/gen_2")
        restore.apply(generation, RecoverySession("s1", RecoveryPhase.COMMITTED))
    }

    @Test(expected = IllegalArgumentException::class)
    fun restoreJob_rejectsReleasingLeasedDb() {
        val restore = RestoreJob()
        restore.releaseDb(RecoverySession("s1", RecoveryPhase.LEASED))
    }

    @Test
    fun recoveryJournal_tracksSessionEntries() {
        val journal = RecoveryJournal()
        journal.append(JournalEntry("s1", "PREPARE", committed = false))
        journal.append(JournalEntry("s2", "PREPARE", committed = false))
        journal.append(JournalEntry("s1", "COMMIT", committed = true))

        assertEquals(2, journal.of("s1").size)
        assertEquals(1, journal.of("s2").size)
    }

    @Test(expected = IllegalStateException::class)
    fun recoveryJournal_forbidsRollbackAfterCommitted() {
        val journal = RecoveryJournal()
        journal.append(JournalEntry("s1", "COMMIT", committed = true))
        journal.append(JournalEntry("s1", "ROLLBACK", committed = false))
    }

    @Test
    fun dummyChecksum_isDeterministicForSamePayload() {
        val payloadA = "nong-san-xanh-backup-v3".toByteArray()
        val payloadB = "nong-san-xanh-backup-v4".toByteArray()
        assertEquals(DummyChecksum.sha256Hex(payloadA), DummyChecksum.sha256Hex(payloadA))
        assertNotEquals(DummyChecksum.sha256Hex(payloadA), DummyChecksum.sha256Hex(payloadB))
    }
}
