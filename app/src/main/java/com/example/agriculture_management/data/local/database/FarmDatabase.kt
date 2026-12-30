package com.example.agriculture_management.data.local.database

import com.example.agriculture_management.data.local.entity.*

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.agriculture_management.data.local.dao.FarmDao
import com.example.agriculture_management.data.local.dao.LandPlotDao
import com.example.agriculture_management.data.local.dao.UserDao
import com.example.agriculture_management.data.local.dao.CropDao
import com.example.agriculture_management.data.local.dao.PlantingDao
import com.example.agriculture_management.data.local.dao.ActivityDao
import com.example.agriculture_management.data.local.dao.HarvestAndInventoryDao
import com.example.agriculture_management.data.local.dao.FinanceDao
import com.example.agriculture_management.data.local.dao.ReminderDao
import com.example.agriculture_management.data.local.dao.ReportDao
import com.example.agriculture_management.data.local.dao.FieldSurveyDao
import com.example.agriculture_management.data.local.dao.PlotCropZoneDao

@Database(
    entities = [
        UserEntity::class,
        FarmEntity::class,
        LandPlotEntity::class,
        CropEntity::class,
        PlantingEntity::class,
        ActivityEntity::class,
        HarvestEntity::class,
        StockLotEntity::class,
        StockMovementEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        ExpenseEntity::class,
        ReminderEntity::class,
        SupplyMove::class,
        FieldSurveyEntity::class,
        PlotCropZoneEntity::class
    ],
    version = 12,
    exportSchema = true
)
abstract class FarmDatabase : RoomDatabase() {
    abstract fun backupDao(): com.example.agriculture_management.data.local.dao.FarmBackupDao
    abstract fun userDao(): UserDao
    abstract fun farmDao(): FarmDao
    abstract fun plotDao(): LandPlotDao
    abstract fun cropDao(): CropDao
    abstract fun plantingDao(): PlantingDao
    abstract fun activityDao(): ActivityDao
    abstract fun harvestAndInventoryDao(): HarvestAndInventoryDao
    abstract fun financeDao(): FinanceDao
    abstract fun reminderDao(): ReminderDao
    abstract fun reportDao(): ReportDao
    abstract fun fieldSurveyDao(): FieldSurveyDao
    abstract fun plotCropZoneDao(): PlotCropZoneDao

    companion object {
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(plots)").use { cursor ->
                    val nameIndex = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIndex >= 0) columns += cursor.getString(nameIndex)
                    }
                }
                if ("latitude" !in columns) {
                    db.execSQL("ALTER TABLE plots ADD COLUMN latitude REAL")
                }
                if ("longitude" !in columns) {
                    db.execSQL("ALTER TABLE plots ADD COLUMN longitude REAL")
                }
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(activities)").use { cursor ->
                    val nameIndex = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIndex >= 0) columns += cursor.getString(nameIndex)
                    }
                }
                if ("isolationDays" !in columns) {
                    db.execSQL("ALTER TABLE activities ADD COLUMN isolationDays INTEGER")
                }
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS plot_crop_zones (
                      plotId TEXT NOT NULL PRIMARY KEY,
                      gridRows INTEGER NOT NULL,
                      gridCols INTEGER NOT NULL,
                      cells TEXT NOT NULL,
                      updatedAt INTEGER NOT NULL,
                      FOREIGN KEY(plotId) REFERENCES plots(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE field_surveys ADD COLUMN cropId TEXT")
                db.execSQL("ALTER TABLE field_surveys ADD COLUMN gridSize INTEGER NOT NULL DEFAULT 3")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(field_surveys)").use { cursor ->
                    val nameIndex = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIndex >= 0) columns += cursor.getString(nameIndex)
                    }
                }
                val cropExpr = if ("cropId" in columns) "cropId" else "NULL"
                val rowsExpr = when {
                    "gridRows" in columns -> "COALESCE(gridRows, 3)"
                    "gridSize" in columns -> "COALESCE(gridSize, 3)"
                    else -> "3"
                }
                val colsExpr = when {
                    "gridCols" in columns -> "COALESCE(gridCols, 3)"
                    "gridSize" in columns -> "COALESCE(gridSize, 3)"
                    else -> "3"
                }
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS field_surveys_new (
                      id TEXT NOT NULL PRIMARY KEY,
                      plotId TEXT NOT NULL,
                      zones TEXT NOT NULL,
                      note TEXT NOT NULL,
                      estimatedKg INTEGER,
                      observedAt INTEGER NOT NULL,
                      moistureZones TEXT,
                      cropId TEXT,
                      gridRows INTEGER NOT NULL DEFAULT 3,
                      gridCols INTEGER NOT NULL DEFAULT 3,
                      FOREIGN KEY(plotId) REFERENCES plots(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO field_surveys_new (
                      id, plotId, zones, note, estimatedKg, observedAt, moistureZones, cropId, gridRows, gridCols
                    )
                    SELECT id, plotId, zones, note, estimatedKg, observedAt, moistureZones, $cropExpr, $rowsExpr, $colsExpr
                    FROM field_surveys
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE field_surveys")
                db.execSQL("ALTER TABLE field_surveys_new RENAME TO field_surveys")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_field_surveys_plotId_observedAt ON field_surveys (plotId, observedAt)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE supply_moves (
                    id TEXT NOT NULL PRIMARY KEY, farmId TEXT NOT NULL,
                    name TEXT NOT NULL, unit TEXT NOT NULL,
                    milli INTEGER NOT NULL, occurredAt INTEGER NOT NULL)""")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_users ADD COLUMN phone TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE app_users ADD COLUMN passwordHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE crops ADD COLUMN growthDays INTEGER")
                db.execSQL("ALTER TABLE crops ADD COLUMN note TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE crops ADD COLUMN photoUri TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE activities ADD COLUMN photoUri TEXT")
                db.execSQL("ALTER TABLE harvests ADD COLUMN photoUri TEXT")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS field_surveys (
                      id TEXT NOT NULL PRIMARY KEY, plotId TEXT NOT NULL, zones TEXT NOT NULL,
                      note TEXT NOT NULL, estimatedKg INTEGER, observedAt INTEGER NOT NULL,
                      FOREIGN KEY(plotId) REFERENCES plots(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_field_surveys_plotId_observedAt ON field_surveys (plotId, observedAt)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE field_surveys ADD COLUMN moistureZones TEXT")
                db.execSQL("ALTER TABLE activities ADD COLUMN irrigationMinutes INTEGER")
            }
        }
    }
}
