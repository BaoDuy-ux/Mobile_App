package com.example.agriculture_management.data.local.database

import android.content.Context
import androidx.room.Room

object FarmDatabaseProvider {
    @Volatile
    private var instance: FarmDatabase? = null

    fun get(context: Context): FarmDatabase =
        instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                FarmDatabase::class.java,
                "nong_san_xanh.db"
            )
                .addMigrations(
                    FarmDatabase.MIGRATION_2_3,
                    FarmDatabase.MIGRATION_3_4,
                    FarmDatabase.MIGRATION_4_5,
                    FarmDatabase.MIGRATION_5_6,
                    FarmDatabase.MIGRATION_6_7,
                    FarmDatabase.MIGRATION_7_8,
                    FarmDatabase.MIGRATION_8_9,
                    FarmDatabase.MIGRATION_9_10,
                    FarmDatabase.MIGRATION_10_11,
                    FarmDatabase.MIGRATION_11_12
                )
                .fallbackToDestructiveMigrationOnDowngrade(true)
                .build()
                .also { instance = it }
        }
}
