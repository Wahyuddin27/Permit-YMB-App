package com.example.data.local

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.example.data.model.WorkPermitSubmission
import com.example.platform.PlatformContext

@Suppress("KotlinNoActualForExpect")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

@Database(
    entities = [WorkPermitSubmission::class],
    version = 3,
    exportSchema = false,
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun workPermitDao(): WorkPermitDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "ALTER TABLE work_permit_submissions ADD COLUMN email TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "ALTER TABLE work_permit_submissions ADD COLUMN retryCount INTEGER NOT NULL DEFAULT 0"
                )
                connection.execSQL(
                    "ALTER TABLE work_permit_submissions ADD COLUMN lastSyncAttemptMillis INTEGER"
                )
            }
        }

        fun getInstance(context: PlatformContext): AppDatabase = AppDatabaseProvider.getInstance(context)
    }
}

expect object AppDatabaseProvider {
    fun getInstance(context: PlatformContext): AppDatabase
}
