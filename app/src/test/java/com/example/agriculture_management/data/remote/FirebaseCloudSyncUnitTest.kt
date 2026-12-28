package com.example.agriculture_management.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirebaseCloudSyncUnitTest {

    @Test
    fun splitAndJoinBackupChunks_roundTripsSingleAndMultiChunkPayloads() {
        val small = """{"version":10,"users":[]}"""
        val smallChunks = splitBackupIntoChunks(small, chunkSize = 100)
        assertEquals(1, smallChunks.size)
        assertEquals(small, joinBackupChunks(listOf(0 to smallChunks[0]), 1))

        val large = buildString {
            repeat(50_000) { append("{\"i\":$it,\"n\":\"Rau cải xanh\"},") }
        }
        val chunks = splitBackupIntoChunks(large, chunkSize = 450_000)
        assertEquals(true, chunks.size >= 3)
        // Reassemble out of order to confirm index-based ordering
        val indexed = chunks.mapIndexed { idx, piece -> idx to piece }.reversed()
        assertEquals(large, joinBackupChunks(indexed, chunks.size))

        // Missing chunk or empty expected count must return null
        assertNull(joinBackupChunks(indexed.drop(1), chunks.size))
        assertNull(joinBackupChunks(indexed, 0))
    }

    @Test
    fun splitBackupIntoChunks_handlesEmptyInput() {
        val chunks = splitBackupIntoChunks("")
        assertEquals(1, chunks.size)
        assertEquals("", joinBackupChunks(listOf(0 to chunks[0]), 1))
    }
}
