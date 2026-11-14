package com.tripperwipper.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.tripperwipper.app.telemetry.SpeedBracket

class SpeedBracketConverter {
    @TypeConverter
    fun fromBracket(bracket: SpeedBracket): String = bracket.name

    @TypeConverter
    fun toBracket(value: String): SpeedBracket =
        SpeedBracket.entries.firstOrNull { it.name == value } ?: SpeedBracket.SLOW_TRAFFIC
}

@Database(
    entities = [RideEntity::class, RidePointEntity::class, FuelLogEntity::class],
    version = 3,
    exportSchema = false
)
@TypeConverters(SpeedBracketConverter::class)
abstract class RideDatabase : RoomDatabase() {
    abstract fun rideDao(): RideDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE rides ADD COLUMN syncedToCloud INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE rides ADD COLUMN remoteId TEXT")
                db.execSQL("ALTER TABLE rides ADD COLUMN userId TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fuel_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestampEpochMs` INTEGER NOT NULL,
                        `timeZoneId` TEXT NOT NULL,
                        `odometerKm` REAL NOT NULL,
                        `fuelLiters` REAL NOT NULL,
                        `pricePerLiter` REAL NOT NULL,
                        `totalCost` REAL NOT NULL,
                        `syncedToCloud` INTEGER NOT NULL DEFAULT 0,
                        `remoteId` TEXT,
                        `userId` TEXT
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: RideDatabase? = null

        fun getInstance(context: Context): RideDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RideDatabase::class.java,
                    "tripperwipper_rides.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
