package com.example.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.data.model.AppThemeMode
import com.example.data.model.SheetSyncConfig
import com.example.data.model.WorkPermitDraft
import com.example.platform.PlatformContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

expect fun getOrCreatePreferencesDataStore(
    context: PlatformContext,
    fileName: String,
): DataStore<Preferences>

class SheetConfigStore(private val context: PlatformContext) {
    private object Keys {
        val APPS_SCRIPT_URL = stringPreferencesKey("apps_script_url")
        val AUTO_SYNC_ON_SUBMIT = booleanPreferencesKey("auto_sync_on_submit")
        val UPLOAD_FILES_TO_OWNER_DRIVE = booleanPreferencesKey("upload_files_to_owner_drive")
        val FORM_DRAFT_JSON = stringPreferencesKey("form_draft_json")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VERSION_MANIFEST_URL = stringPreferencesKey("version_manifest_url")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val dataStore: DataStore<Preferences>
        get() = getOrCreatePreferencesDataStore(context, "sheet_sync_config.preferences_pb")

    val configFlow: Flow<SheetSyncConfig> = dataStore.data.map { prefs ->
        val storedUrl = prefs[Keys.APPS_SCRIPT_URL].orEmpty()
        val resolvedUrl = if (storedUrl.isBlank() || storedUrl in LEGACY_APPS_SCRIPT_URLS) {
            DEFAULT_APPS_SCRIPT_URL
        } else {
            storedUrl
        }
        SheetSyncConfig(
            appsScriptUrl = resolvedUrl,
            autoSyncOnSubmit = prefs[Keys.AUTO_SYNC_ON_SUBMIT] ?: true,
            uploadFilesToOwnerDrive = prefs[Keys.UPLOAD_FILES_TO_OWNER_DRIVE] ?: true,
        )
    }

    val themeModeFlow: Flow<AppThemeMode> = dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE].orEmpty()
        AppThemeMode.entries.firstOrNull { it.name == raw } ?: AppThemeMode.SYSTEM
    }

    val versionManifestUrlFlow: Flow<String> = dataStore.data.map { prefs ->
        val stored = prefs[Keys.VERSION_MANIFEST_URL].orEmpty().trim()
        stored.ifBlank { DEFAULT_VERSION_MANIFEST_URL }
    }

    suspend fun getConfig(): SheetSyncConfig = configFlow.first()

    suspend fun getThemeMode(): AppThemeMode = themeModeFlow.first()

    suspend fun getVersionManifestUrl(): String = versionManifestUrlFlow.first()

    suspend fun saveThemeMode(mode: AppThemeMode) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun saveVersionManifestUrl(url: String) {
        val normalized = url.trim().ifBlank { DEFAULT_VERSION_MANIFEST_URL }
        dataStore.edit { prefs ->
            prefs[Keys.VERSION_MANIFEST_URL] = normalized
        }
    }

    companion object {
        private val LEGACY_APPS_SCRIPT_URLS = setOf(
            "https://script.google.com/macros/s/AKfycbxYloQ7lvib6hkvTRyd4eNqagRubnlZuXW7qKdSUpDoHLvuPwiHGEmJc6Az-QNE3LKm/exec",
            "https://script.google.com/macros/s/AKfycbzJr9sHTsY7nq6LT9vnnenl6_tp06i40N1HygWuZhLxEpV6CkSZmLfOQGC8Gl2QZoxE/exec",
            "https://script.google.com/macros/s/AKfycbyOyXRkl9KRNQuHaeKENen_4SLmE82egj6upxP93r3TIGL2KRB70Ift9-Z6zkn6uLC9/exec",
        )
        const val DEFAULT_APPS_SCRIPT_URL =
            "https://script.google.com/macros/s/AKfycbxjuNE45Qp2crOh-so-Xh6i6Io1xV2YYnq7zJzviYL-BMgEY5aCLP9ch-AJcqIYnIRP/exec"
        const val DEFAULT_VERSION_MANIFEST_URL =
            "https://raw.githubusercontent.com/Wahyuddin27/Permit-YMB-App/refs/heads/main/version.json"
    }

    suspend fun saveConfig(
        appsScriptUrl: String,
        autoSyncOnSubmit: Boolean,
        uploadFilesToOwnerDrive: Boolean,
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.APPS_SCRIPT_URL] = appsScriptUrl.trim()
            prefs[Keys.AUTO_SYNC_ON_SUBMIT] = autoSyncOnSubmit
            prefs[Keys.UPLOAD_FILES_TO_OWNER_DRIVE] = uploadFilesToOwnerDrive
        }
    }

    suspend fun loadDraft(): WorkPermitDraft? {
        val raw = dataStore.data.first()[Keys.FORM_DRAFT_JSON].orEmpty()
        if (raw.isBlank()) return null
        return runCatching {
            json.decodeFromString(WorkPermitDraft.serializer(), raw)
        }.getOrNull()
    }

    suspend fun saveDraft(draft: WorkPermitDraft) {
        val serialized = json.encodeToString(WorkPermitDraft.serializer(), draft)
        dataStore.edit { prefs ->
            prefs[Keys.FORM_DRAFT_JSON] = serialized
        }
    }

    suspend fun clearDraft() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.FORM_DRAFT_JSON)
        }
    }
}
