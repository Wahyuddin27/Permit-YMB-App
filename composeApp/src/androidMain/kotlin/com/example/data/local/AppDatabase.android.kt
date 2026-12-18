package com.example.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.example.platform.PlatformContext
import kotlinx.coroutines.Dispatchers
import okio.Path.Companion.toPath

actual object AppDatabaseProvider {
    @Volatile
    private var INSTANCE: AppDatabase? = null

    actual fun getInstance(context: PlatformContext): AppDatabase {
        return INSTANCE ?: synchronized(this) {
            val appContext = context.androidContext.applicationContext
            val dbFile = appContext.getDatabasePath("izin_kerja.db")
            Room.databaseBuilder<AppDatabase>(
                context = appContext,
                name = dbFile.absolutePath,
            )
                .setQueryCoroutineContext(Dispatchers.IO)
                .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
                .build()
                .also { INSTANCE = it }
        }
    }
}

private val androidDataStoreLock = Any()
private val androidDataStores = mutableMapOf<String, DataStore<Preferences>>()

actual fun getOrCreatePreferencesDataStore(
    context: PlatformContext,
    fileName: String,
): DataStore<Preferences> {
    val appContext = context.androidContext.applicationContext
    val file = appContext.filesDir.resolve("datastore/$fileName").also {
        it.parentFile?.mkdirs()
    }
    val key = file.absolutePath
    return androidDataStores[key] ?: synchronized(androidDataStoreLock) {
        androidDataStores[key] ?: PreferenceDataStoreFactory.createWithPath(
            produceFile = { key.toPath() }
        ).also { androidDataStores[key] = it }
    }
}
