package com.example.agriculture_management

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.agriculture_management.data.local.database.FarmDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FarmDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FarmDatabase::class.java
    )

    @Test
    fun migrate7To8_createsSupplyMovesAndKeepsExistingRows() {
        helper.createDatabase(DB_V7, 7).use { db ->
            db.execSQL(
                "INSERT INTO app_users (id, email, displayName, phone, passwordHash, status, createdAt, updatedAt) " +
                    "VALUES ('u1', 'thien@nongsanxanh.vn', 'Thiện', '0900000000', 'hash', 'ACTIVE', 1, 1)"
            )
            db.execSQL(
                "INSERT INTO farms (id, ownerId, name, address, timezone, createdAt, updatedAt) " +
                    "VALUES ('farm-legacy', 'u1', 'Nông trại cũ', 'Cần Thơ', 'Asia/Bangkok', 1, 1)"
            )
            db.execSQL(
                "INSERT INTO plots (id, farmId, name, areaM2, location, note, photoUri, archived, createdAt, updatedAt) " +
                    "VALUES ('plot-legacy', 'farm-legacy', 'Thửa 1', 120000, 'Bờ kênh', '', NULL, 0, 1, 1)"
            )
        }

        val migrated = helper.runMigrationsAndValidate(DB_V7, 8, true, FarmDatabase.MIGRATION_7_8)

        migrated.query("SELECT COUNT(*) FROM plots WHERE id = 'plot-legacy'").use { cursor ->
            cursor.moveToFirst()
            assertEquals(1, cursor.getInt(0))
        }
        migrated.execSQL(
            "INSERT INTO supply_moves (id, farmId, name, unit, milli, occurredAt) " +
                "VALUES ('move-1', 'farm-legacy', 'NPK', 'kg', 3000, 1000)"
        )
        migrated.query("SELECT farmId, name, milli FROM supply_moves WHERE id = 'move-1'").use { cursor ->
            cursor.moveToFirst()
            assertEquals("farm-legacy", cursor.getString(0))
            assertEquals("NPK", cursor.getString(1))
            assertEquals(3000L, cursor.getLong(2))
        }
        migrated.close()
    }

    @Test
    fun migrate2To8_appliesEveryMigrationInOrderWithoutLosingData() {
        helper.createDatabase(DB_V2, 2).use { db ->
            db.execSQL(
                "INSERT INTO app_users (id, email, displayName, status, createdAt, updatedAt) " +
                    "VALUES ('u1', 'thien@nongsanxanh.vn', 'Thiện', 'ACTIVE', 1, 1)"
            )
            db.execSQL(
                "INSERT INTO farms (id, ownerId, name, address, timezone, createdAt, updatedAt) " +
                    "VALUES ('farm-legacy', 'u1', 'Nông trại cũ', 'Cần Thơ', 'Asia/Bangkok', 1, 1)"
            )
            db.execSQL(
                "INSERT INTO plots (id, farmId, name, areaM2, location, note, photoUri, archived, createdAt, updatedAt) " +
                    "VALUES ('plot-legacy', 'farm-legacy', 'Thửa 1', 120000, 'Bờ kênh', '', NULL, 0, 1, 1)"
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            DB_V2,
            8,
            true,
            FarmDatabase.MIGRATION_2_3,
            FarmDatabase.MIGRATION_3_4,
            FarmDatabase.MIGRATION_4_5,
            FarmDatabase.MIGRATION_5_6,
            FarmDatabase.MIGRATION_6_7,
            FarmDatabase.MIGRATION_7_8
        )

        migrated.query("SELECT displayName, phone FROM app_users WHERE id = 'u1'").use { cursor ->
            cursor.moveToFirst()
            assertEquals("Thiện", cursor.getString(0))
            assertEquals("", cursor.getString(1))
        }
        migrated.query("SELECT COUNT(*) FROM plots WHERE id = 'plot-legacy'").use { cursor ->
            cursor.moveToFirst()
            assertEquals(1, cursor.getInt(0))
        }
        migrated.query("SELECT COUNT(*) FROM field_surveys").use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }
        migrated.query("SELECT COUNT(*) FROM supply_moves").use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }
        migrated.close()
    }

    private companion object {
        const val DB_V7 = "migration-test-v7.db"
        const val DB_V2 = "migration-test-v2.db"
    }
}
