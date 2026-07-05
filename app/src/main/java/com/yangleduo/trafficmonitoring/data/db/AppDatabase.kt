package com.yangleduo.trafficmonitoring.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.yangleduo.trafficmonitoring.data.db.dao.TrafficUsageDao
import com.yangleduo.trafficmonitoring.data.db.entity.AlertEventEntity
import com.yangleduo.trafficmonitoring.data.db.entity.QuotaSettingsEntity
import com.yangleduo.trafficmonitoring.data.db.entity.TrafficUsageEntity

private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE quota_settings ADD COLUMN notificationLimit INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE alert_event ADD COLUMN notifyCount INTEGER NOT NULL DEFAULT 1")
    }
}

private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE traffic_usage ADD COLUMN category TEXT NOT NULL DEFAULT 'OTHER'")
        db.execSQL("CREATE INDEX index_traffic_usage_category_startAt ON traffic_usage(category, startAt)")
    }
}

@Database(
    entities = [
        TrafficUsageEntity::class,
        QuotaSettingsEntity::class,
        AlertEventEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trafficUsageDao(): TrafficUsageDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "traffic_monitor.db"
                )
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
