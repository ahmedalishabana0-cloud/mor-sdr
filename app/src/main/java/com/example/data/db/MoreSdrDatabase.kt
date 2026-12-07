package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        SurveyPointEntity::class,
        ObservationEntity::class,
        BenchmarkEntity::class,
        FileHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MoreSdrDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun pointDao(): PointDao
    abstract fun observationDao(): ObservationDao
    abstract fun benchmarkDao(): BenchmarkDao
    abstract fun fileHistoryDao(): FileHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: MoreSdrDatabase? = null

        fun getInstance(context: Context): MoreSdrDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MoreSdrDatabase::class.java,
                    "moresdr_survey_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
