package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        SnapshotEntity::class,
        PendingChangeEntity::class,
        BuildRecordEntity::class,
        ApkDownloadEntity::class,
        TestRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class APKJetDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun snapshotDao(): SnapshotDao
    abstract fun pendingChangeDao(): PendingChangeDao
    abstract fun buildRecordDao(): BuildRecordDao
    abstract fun apkDownloadDao(): ApkDownloadDao
    abstract fun testRecordDao(): TestRecordDao

    companion object {
        @Volatile
        private var INSTANCE: APKJetDatabase? = null

        fun getInstance(context: Context): APKJetDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    APKJetDatabase::class.java,
                    "apkjet_workspace.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
