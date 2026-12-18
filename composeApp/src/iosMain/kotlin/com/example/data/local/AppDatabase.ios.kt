package com.example.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.example.platform.PlatformContext
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.Path.Companion.toPath
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

@OptIn(ExperimentalForeignApi::class)
internal fun iosDocumentDirectoryPath(): String {
    val url = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return requireNotNull(url?.path) { "Unable to resolve iOS NSDocumentDirectory" }
}

actual object AppDatabaseProvider {
    private var instance: AppDatabase? = null

    actual fun getInstance(context: PlatformContext): AppDatabase {
        return instance ?: run {
            val dbPath = "${iosDocumentDirectoryPath()}/izin_kerja.db"
            Room.databaseBuilder<AppDatabase>(name = dbPath)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
                .build()
                .also { instance = it }
        }
    }
}

private val iosDataStores = mutableMapOf<String, DataStore<Preferences>>()

actual fun getOrCreatePreferencesDataStore(
    context: PlatformContext,
    fileName: String,
): DataStore<Preferences> {
    val path = "${iosDocumentDirectoryPath()}/$fileName"
    return iosDataStores[path] ?: PreferenceDataStoreFactory.createWithPath(
        produceFile = { path.toPath() }
    ).also { iosDataStores[path] = it }
}
