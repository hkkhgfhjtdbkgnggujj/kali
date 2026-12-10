package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DistroInstanceEntity::class,
        InstalledPackageEntity::class,
        CommandHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class TuxBoxDatabase : RoomDatabase() {
    abstract fun distroDao(): DistroDao
    abstract fun packageDao(): PackageDao
    abstract fun historyDao(): HistoryDao

    companion object {
        @Volatile
        private var INSTANCE: TuxBoxDatabase? = null

        fun getInstance(context: Context): TuxBoxDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TuxBoxDatabase::class.java,
                    "tuxbox_database"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
