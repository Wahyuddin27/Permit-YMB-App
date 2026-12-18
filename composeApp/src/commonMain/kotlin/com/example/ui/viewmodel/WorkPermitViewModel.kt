package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.CapturedPhotoFile
import com.example.data.local.LocalAttachmentStorage
import com.example.data.local.PickedMediaFile
import com.example.data.local.SheetConfigStore
import com.example.data.model.AppThemeMode
import com.example.data.model.AppUpdateUiState
import com.example.data.model.DashboardSummary
import com.example.data.model.LocalAttachment
import com.example.data.model.RemoteAppVersion
import com.example.data.model.SheetSyncConfig
import com.example.data.model.SyncStatus
import com.example.data.model.WorkPermitFormOptions
import com.example.data.model.WorkPermitFormState
import com.example.data.model.WorkPermitSubmission
import com.example.data.model.WorkPermitValidator
import com.example.data.remote.AppUpdateClient
import com.example.data.remote.AppsScriptSyncClient
import com.example.data.remote.AppsScriptTemplate
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.RetryBackoffPolicy
import com.example.data.remote.SheetStatsResponse
import com.example.data.repository.AppUpdateRepository
import com.example.data.repository.WorkPermitRepository
import com.example.platform.PlatformAppUpdater
import com.example.platform.PlatformContext
import com.example.platform.currentTimeMillis
import com.example.platform.formatUtcDate
import com.example.platform.todayUtcMillis as platformTodayUtcMillis
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data object Testing : ConnectionTestState
    data class Success(val message: String) : ConnectionTestState
    data class Error(val message: String) : ConnectionTestState
}

sealed interface DiagramUiState {
    data object Idle : DiagramUiState
    data object Loading : DiagramUiState
    data class Success(val stats: SheetStatsResponse) : DiagramUiState
    data class ScriptUpdateRequired(
        val message: String,
        val scriptCode: String,
    ) : DiagramUiState
    data class Error(
        val message: String,
        val isOffline: Boolean = false,
    ) : DiagramUiState
}

class WorkPermitViewModel(
    platformContext: PlatformContext,
) : ViewModel() {
    private val networkMonitor = NetworkMonitor(platformContext)

    private val configStore = SheetConfigStore(platformContext)
    private val platformUpdater = PlatformAppUpdater(platformContext)

    private val repository = WorkPermitRepository(
        dao = AppDatabase.getInstance(platformContext).workPermitDao(),
        attachmentStorage = LocalAttachmentStorage(platformContext),
        configStore = configStore,
        syncClient = AppsScriptSyncClient(),
        networkMonitor = networkMonitor,
    )

    private val appUpdateRepository = AppUpdateRepository(
        configStore = configStore,
        updateClient = AppUpdateClient(),
        networkMonitor = networkMonitor,
        platformUpdater = platformUpdater,
    )

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    private val _formState = MutableStateFlow(WorkPermitFormState())
    val formState: StateFlow<WorkPermitFormState> = _formState.asStateFlow()

    val submissions: StateFlow<List<WorkPermitSubmission>> = repository.submissionsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val dashboardSummary: StateFlow<DashboardSummary> = repository.dashboardSummaryFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DashboardSummary(),
        )

    val sheetConfig: StateFlow<SheetSyncConfig> = repository.configFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SheetSyncConfig(),
        )

    val themeMode: StateFlow<AppThemeMode> = repository.themeModeFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppThemeMode.SYSTEM,
        )

    val versionManifestUrl: StateFlow<String> = appUpdateRepository.manifestUrlFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SheetConfigStore.DEFAULT_VERSION_MANIFEST_URL,
        )

    private val _appUpdateState = MutableStateFlow<AppUpdateUiState>(
        AppUpdateUiState.Idle(
            installed = appUpdateRepository.installedVersion,
            hasManifestUrl = true,
        )
    )
    val appUpdateState: StateFlow<AppUpdateUiState> = _appUpdateState.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    val supportsInAppApkInstall: Boolean = appUpdateRepository.supportsInAppApkInstall

    private val _lastSubmittedRecord = MutableStateFlow<WorkPermitSubmission?>(null)
    val lastSubmittedRecord: StateFlow<WorkPermitSubmission?> = _lastSubmittedRecord.asStateFlow()

    private val _selectedSubmission = MutableStateFlow<WorkPermitSubmission?>(null)
    val selectedSubmission: StateFlow<WorkPermitSubmission?> = _selectedSubmission.asStateFlow()

    private val _isBatchSyncing = MutableStateFlow(false)
    val isBatchSyncing: StateFlow<Boolean> = _isBatchSyncing.asStateFlow()

    private val _connectionTestState = MutableStateFlow<ConnectionTestState>(ConnectionTestState.Idle)
    val connectionTestState: StateFlow<ConnectionTestState> = _connectionTestState.asStateFlow()

    private val _diagramState = MutableStateFlow<DiagramUiState>(DiagramUiState.Idle)
    val diagramState: StateFlow<DiagramUiState> = _diagramState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>()
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var draftSaveJob: Job? = null
    private var flushJob: Job? = null
    private var retryScheduleJob: Job? = null
    private var apkDownloadJob: Job? = null

    private data class AutoSyncSnapshot(
        val online: Boolean,
        val config: SheetSyncConfig,
        val pendingKey: List<String>,
        val hasEligibleNow: Boolean,
        val earliestWaitingDelayMs: Long?,
    )

    init {
        viewModelScope.launch {
            repository.loadDraft()?.let { restored ->
                if (restored.hasAnyInput) {
                    _formState.value = restored
                }
            }
        }

        viewModelScope.launch {
            val savedManifestUrl = appUpdateRepository.getManifestUrl()
            _appUpdateState.value = AppUpdateUiState.Idle(
                installed = appUpdateRepository.installedVersion,
                hasManifestUrl = savedManifestUrl.isNotBlank(),
            )
            if (savedManifestUrl.isNotBlank() && networkMonitor.isCurrentlyOnline()) {
                val result = appUpdateRepository.checkForUpdate(
                    overrideUrl = savedManifestUrl,
                    silent = true,
                )
                _appUpdateState.value = result
                if (result is AppUpdateUiState.UpdateAvailable) {
                    _showUpdateDialog.value = true
                }
            }
        }

        viewModelScope.launch {
            combine(
                networkMonitor.isOnline,
                repository.configFlow,
                repository.submissionsFlow,
            ) { online, config, allSubmissions ->
                val now = currentTimeMillis()
                val pendingItems = allSubmissions.filter {
                    it.syncStatus == SyncStatus.QUEUED.name ||
                        it.syncStatus == SyncStatus.LOCAL_ONLY.name ||
                        it.syncStatus == SyncStatus.FAILED.name
                }
                val pendingKey = pendingItems.map { "${it.id}:${it.syncStatus}:${it.retryCount}" }
                val hasEligibleNow = pendingItems.any {
                    RetryBackoffPolicy.isEligibleForAutoRetry(it, now)
                }
                val earliestWaitingDelayMs = pendingItems
                    .filter { it.retryCount in 1 until RetryBackoffPolicy.MAX_AUTO_RETRIES }
                    .mapNotNull { item ->
                        RetryBackoffPolicy.remainingBackoffMillis(item, now).takeIf { it > 0L }
                    }
                    .minOrNull()

                AutoSyncSnapshot(
                    online = online,
                    config = config,
                    pendingKey = pendingKey,
                    hasEligibleNow = hasEligibleNow,
                    earliestWaitingDelayMs = earliestWaitingDelayMs,
                )
            }
                .distinctUntilChangedBy { Triple(it.online, it.config, it.pendingKey) }
                .collect { snapshot ->
                    val autoSyncReady = snapshot.online &&
                        snapshot.config.appsScriptUrl.isNotBlank() &&
                        snapshot.config.autoSyncOnSubmit

                    if (!autoSyncReady) {
                        retryScheduleJob?.cancel()
                    } else if (snapshot.hasEligibleNow) {
                        retryScheduleJob?.cancel()
                        launchAutoFlushIfIdle()
                    } else if (snapshot.earliestWaitingDelayMs != null) {
                        scheduleRetryAfter(snapshot.earliestWaitingDelayMs)
                    }
                }
        }
    }

    private fun launchAutoFlushIfIdle() {
        if (flushJob?.isActive == true || _isBatchSyncing.value) return
        flushJob = viewModelScope.launch {
            autoFlushQueueIfNeeded()
        }
    }

    private fun scheduleRetryAfter(delayMillis: Long) {
        if (delayMillis <= 0L) return
        retryScheduleJob?.cancel()
        retryScheduleJob = viewModelScope.launch {
            delay(delayMillis)
            if (networkMonitor.isCurrentlyOnline()) {
                launchAutoFlushIfIdle()
            }
        }
    }

    private suspend fun autoFlushQueueIfNeeded() {
        if (_isBatchSyncing.value) return
        _isBatchSyncing.value = true
        val result = try {
            repository.syncPendingWithBackoff(forceIgnoreBackoff = false)
        } finally {
            _isBatchSyncing.value = false
        }

        if (result.successCount > 0) {
            val msg = if (result.failCount == 0) {
                "Koneksi tersedia: ${result.successCount} data antrean otomatis terkirim ke Google Sheet."
            } else {
                "Auto-sync: ${result.successCount} data terkirim ke Google Sheet, ${result.failCount} akan dicoba ulang otomatis."
            }
            _snackbarEvents.emit(msg)
        }

        val nextDelay = result.nextRetryDelayMillis
        if (nextDelay != null && nextDelay > 0L && networkMonitor.isCurrentlyOnline()) {
            scheduleRetryAfter(nextDelay)
        }
    }

    override fun onCleared() {
        super.onCleared()
        retryScheduleJob?.cancel()
        flushJob?.cancel()
        networkMonitor.unregister()
    }

    fun addCapturedPermitDocument(photo: CapturedPhotoFile) {
        viewModelScope.launch {
            if (_formState.value.permitDocuments.size >= WorkPermitFormOptions.MAX_PERMIT_DOCS) {
                _snackbarEvents.emit("Maksimum 5 file Dokumentasi Izin Kerja telah tercapai.")
                return@launch
            }
            repository.importCapturedPhoto(photo, "foto_izin_kerja")
                .onSuccess { attachment ->
                    _formState.update { state ->
                        state.copy(
                            permitDocuments = (state.permitDocuments + attachment).take(WorkPermitFormOptions.MAX_PERMIT_DOCS),
                            errors = state.errors.copy(permitDocsError = null),
                        )
                    }
                    scheduleDraftSave()
                }
                .onFailure { err ->
                    _snackbarEvents.emit(err.message ?: "Gagal menyimpan foto dokumentasi.")
                }
        }
    }

    fun setCapturedLocationPhoto(photo: CapturedPhotoFile) {
        viewModelScope.launch {
            val previous = _formState.value.locationPhoto
            repository.importCapturedPhoto(photo, "foto_lokasi")
                .onSuccess { imported ->
                    if (previous != null) {
                        repository.deleteLocalFile(previous)
                    }
                    _formState.update { state ->
                        state.copy(
                            locationPhoto = imported,
                            errors = state.errors.copy(locationPhotoError = null),
                        )
                    }
                    scheduleDraftSave()
                }
                .onFailure { err ->
                    _snackbarEvents.emit(err.message ?: "Gagal menyimpan foto lokasi.")
                }
        }
    }

    fun selectDepartment(department: String) {
        _formState.update {
            it.copy(
                department = department,
                errors = it.errors.copy(departmentError = null),
            )
        }
        scheduleDraftSave()
    }

    fun updateSignerName(name: String) {
        _formState.update {
            it.copy(
                signerName = name,
                errors = it.errors.copy(signerNameError = null),
            )
        }
        scheduleDraftSave()
    }

    fun selectPermitType(type: String) {
        _formState.update {
            it.copy(
                permitType = type,
                errors = it.errors.copy(
                    permitTypeError = null,
                    permitTypeOtherError = if (type != WorkPermitFormOptions.PERMIT_TYPE_OTHER) null else it.errors.permitTypeOtherError,
                ),
            )
        }
        scheduleDraftSave()
    }

    fun updatePermitTypeOther(value: String) {
        _formState.update {
            it.copy(
                permitType = WorkPermitFormOptions.PERMIT_TYPE_OTHER,
                permitTypeOther = value,
                errors = it.errors.copy(permitTypeError = null, permitTypeOtherError = null),
            )
        }
        scheduleDraftSave()
    }

    fun selectWorkLevel(level: String) {
        _formState.update {
            it.copy(
                workLevel = level,
                errors = it.errors.copy(workLevelError = null),
            )
        }
        scheduleDraftSave()
    }

    fun updateWorkLocation(location: String) {
        _formState.update {
            it.copy(
                workLocation = location,
                errors = it.errors.copy(workLocationError = null),
            )
        }
        scheduleDraftSave()
    }

    fun updateWorkDescription(description: String) {
        _formState.update {
            it.copy(
                workDescription = description,
                errors = it.errors.copy(workDescriptionError = null),
            )
        }
        scheduleDraftSave()
    }

    fun selectStartDate(utcMillis: Long) {
        val formatted = formatUtcDate(utcMillis)
        _formState.update { state ->
            val endMillis = state.endDateMillis
            val dateRangeError = if (endMillis != null && endMillis < utcMillis) {
                "Tanggal berakhir tidak boleh sebelum tanggal mulai"
            } else {
                null
            }
            state.copy(
                startDateMillis = utcMillis,
                startDateFormatted = formatted,
                errors = state.errors.copy(
                    startDateError = null,
                    endDateError = dateRangeError,
                ),
            )
        }
        scheduleDraftSave()
    }

    fun selectEndDate(utcMillis: Long) {
        val formatted = formatUtcDate(utcMillis)
        _formState.update { state ->
            val startMillis = state.startDateMillis
            val dateRangeError = if (startMillis != null && utcMillis < startMillis) {
                "Tanggal berakhir tidak boleh sebelum tanggal mulai"
            } else {
                null
            }
            state.copy(
                endDateMillis = utcMillis,
                endDateFormatted = formatted,
                errors = state.errors.copy(endDateError = dateRangeError),
            )
        }
        scheduleDraftSave()
    }

    fun todayUtcMillis(): Long = platformTodayUtcMillis()

    fun updateRemarks(remarks: String) {
        _formState.update { it.copy(remarks = remarks) }
        scheduleDraftSave()
    }

    fun addPermitDocuments(files: List<PickedMediaFile>) {
        if (files.isEmpty()) return
        viewModelScope.launch {
            val currentCount = _formState.value.permitDocuments.size
            val remainingSlots = WorkPermitFormOptions.MAX_PERMIT_DOCS - currentCount
            if (remainingSlots <= 0) {
                _snackbarEvents.emit("Maksimum 5 file Dokumentasi Izin Kerja telah tercapai.")
                return@launch
            }
            val toProcess = files.take(remainingSlots)
            if (files.size > remainingSlots) {
                _snackbarEvents.emit("Hanya $remainingSlots file tambahan yang diproses (maks 5 file).")
            }

            val added = mutableListOf<LocalAttachment>()
            for (media in toProcess) {
                repository.importLocalFile(media)
                    .onSuccess { added.add(it) }
                    .onFailure { err ->
                        _snackbarEvents.emit(err.message ?: "Gagal membaca file lampiran.")
                    }
            }
            if (added.isNotEmpty()) {
                _formState.update { state ->
                    state.copy(
                        permitDocuments = (state.permitDocuments + added).take(WorkPermitFormOptions.MAX_PERMIT_DOCS),
                        errors = state.errors.copy(permitDocsError = null),
                    )
                }
                scheduleDraftSave()
            }
        }
    }

    fun removePermitDocument(attachment: LocalAttachment) {
        viewModelScope.launch {
            repository.deleteLocalFile(attachment)
            _formState.update { state ->
                state.copy(
                    permitDocuments = state.permitDocuments.filterNot { it.id == attachment.id }
                )
            }
            scheduleDraftSave()
        }
    }

    fun setLocationPhoto(media: PickedMediaFile?) {
        if (media == null) return
        viewModelScope.launch {
            val previous = _formState.value.locationPhoto
            repository.importLocalFile(media)
                .onSuccess { imported ->
                    if (previous != null) {
                        repository.deleteLocalFile(previous)
                    }
                    _formState.update { state ->
                        state.copy(
                            locationPhoto = imported,
                            errors = state.errors.copy(locationPhotoError = null),
                        )
                    }
                    scheduleDraftSave()
                }
                .onFailure { err ->
                    _snackbarEvents.emit(err.message ?: "Gagal memuat foto lokasi.")
                }
        }
    }

    fun removeLocationPhoto() {
        val current = _formState.value.locationPhoto ?: return
        viewModelScope.launch {
            repository.deleteLocalFile(current)
            _formState.update { it.copy(locationPhoto = null) }
            scheduleDraftSave()
        }
    }

    fun submitForm(onValidationFailed: (Int) -> Unit = {}) {
        val current = _formState.value
        val errors = WorkPermitValidator.validateAll(current)
        if (errors.hasErrors) {
            _formState.update { it.copy(errors = errors) }
            val firstErrorOffset = WorkPermitValidator.firstErrorSectionOffset(errors) ?: 0
            val missing = WorkPermitValidator.missingFieldLabels(current)
            val preview = missing.take(3).joinToString(", ")
            val suffix = if (missing.size > 3) " (+${missing.size - 3} lainnya)" else ""
            viewModelScope.launch {
                _snackbarEvents.emit("Mohon lengkapi kolom wajib: $preview$suffix.")
            }
            onValidationFailed(firstErrorOffset)
            return
        }

        viewModelScope.launch {
            draftSaveJob?.cancel()
            _formState.update { it.copy(isSubmitting = true) }
            val saved = repository.saveAndOptionallySync(current)
            _lastSubmittedRecord.value = saved
            _formState.value = WorkPermitFormState()
            _snackbarEvents.emit(buildSubmissionSnackbarMessage(saved))
        }
    }

    fun dismissSubmittedDialog() {
        _lastSubmittedRecord.value = null
    }

    fun clearForm() {
        val current = _formState.value
        viewModelScope.launch {
            draftSaveJob?.cancel()
            current.permitDocuments.forEach { repository.deleteLocalFile(it) }
            current.locationPhoto?.let { repository.deleteLocalFile(it) }
            repository.clearDraft()
            _formState.value = WorkPermitFormState()
            _snackbarEvents.emit("Formulir dikosongkan.")
        }
    }

    fun selectSubmission(submission: WorkPermitSubmission?) {
        _selectedSubmission.value = submission
    }

    fun retrySync(submissionId: Long) {
        viewModelScope.launch {
            val result = repository.syncSubmission(submissionId)
            result.onSuccess { msg ->
                _snackbarEvents.emit(msg)
                refreshSelectedSubmission(submissionId)
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "Gagal mengirim ke Google Sheet.")
                refreshSelectedSubmission(submissionId)
            }
        }
    }

    fun syncAllUnsynced() {
        if (_isBatchSyncing.value) return
        retryScheduleJob?.cancel()
        viewModelScope.launch {
            if (!networkMonitor.isCurrentlyOnline()) {
                _snackbarEvents.emit("Perangkat sedang offline. Antrean akan dikirim otomatis saat online.")
                return@launch
            }
            _isBatchSyncing.value = true
            val result = try {
                repository.syncPendingWithBackoff(forceIgnoreBackoff = true)
            } finally {
                _isBatchSyncing.value = false
            }
            val msg = when {
                result.successCount == 0 && result.failCount == 0 ->
                    "Tidak ada antrean yang siap dikirim. Periksa URL Google Sheet."
                result.failCount == 0 ->
                    "${result.successCount} data berhasil dikirim ke Google Sheet."
                else ->
                    "${result.successCount} berhasil dikirim, ${result.failCount} gagal (coba ulang otomatis dijadwalkan)."
            }
            _snackbarEvents.emit(msg)
            val nextDelay = result.nextRetryDelayMillis
            if (nextDelay != null && nextDelay > 0L && networkMonitor.isCurrentlyOnline()) {
                scheduleRetryAfter(nextDelay)
            }
        }
    }

    fun deleteSubmission(submission: WorkPermitSubmission) {
        viewModelScope.launch {
            repository.deleteSubmission(submission)
            if (_selectedSubmission.value?.id == submission.id) {
                _selectedSubmission.value = null
            }
            _snackbarEvents.emit("Rekapan lokal dihapus.")
        }
    }

    fun parsePermitDocs(submission: WorkPermitSubmission): List<LocalAttachment> =
        repository.parsePermitDocuments(submission)

    fun parseLocationPhoto(submission: WorkPermitSubmission): LocalAttachment? =
        repository.parseLocationPhoto(submission)

    fun openAttachment(attachment: LocalAttachment) {
        val opened = repository.openAttachment(attachment)
        if (!opened) {
            viewModelScope.launch {
                _snackbarEvents.emit("Tidak ada aplikasi untuk membuka jenis file ini.")
            }
        }
    }

    fun saveSheetConfig(
        appsScriptUrl: String,
        autoSyncOnSubmit: Boolean,
        uploadFilesToOwnerDrive: Boolean,
    ) {
        viewModelScope.launch {
            repository.saveSheetConfig(appsScriptUrl, autoSyncOnSubmit, uploadFilesToOwnerDrive)
            _snackbarEvents.emit("Pengaturan Google Sheet disimpan.")
        }
    }

    fun testSheetConnection(url: String) {
        viewModelScope.launch {
            _connectionTestState.value = ConnectionTestState.Testing
            repository.testConnection(url)
                .onSuccess { msg ->
                    _connectionTestState.value = ConnectionTestState.Success(msg)
                }
                .onFailure { err ->
                    _connectionTestState.value = ConnectionTestState.Error(
                        err.message ?: "Gagal menghubungi endpoint Google Sheet."
                    )
                }
        }
    }

    fun resetConnectionTestState() {
        _connectionTestState.value = ConnectionTestState.Idle
    }

    fun loadDiagramStatsIfNeeded() {
        val current = _diagramState.value
        val hasAllCharts = current is DiagramUiState.Success &&
            current.stats.namaPenandatanganCounts != null &&
            current.stats.lokasiPekerjaanCounts != null
        refreshDiagramStats(silent = hasAllCharts)
    }

    fun refreshDiagramStats() = refreshDiagramStats(silent = false)

    fun refreshDiagramStats(silent: Boolean) {
        if (_diagramState.value is DiagramUiState.Loading) return
        viewModelScope.launch {
            val previousState = _diagramState.value
            if (!silent) {
                _diagramState.value = DiagramUiState.Loading
            }
            repository.fetchDriveChartStats()
                .onSuccess { stats ->
                    if (stats.departemenCounts != null && stats.totalResponses != null) {
                        _diagramState.value = DiagramUiState.Success(stats)
                    } else if (!silent) {
                        _diagramState.value = DiagramUiState.ScriptUpdateRequired(
                            message = "Endpoint Google Apps Script aktif, namun fungsi doGet belum mengembalikan data diagram Google Sheet.",
                            scriptCode = AppsScriptTemplate.CODE_GS,
                        )
                    }
                }
                .onFailure { err ->
                    if (silent && previousState is DiagramUiState.Success) {
                        _diagramState.value = previousState
                    } else {
                        _diagramState.value = DiagramUiState.Error(
                            message = err.message ?: "Gagal mengambil data diagram dari Google Drive.",
                            isOffline = !networkMonitor.isCurrentlyOnline(),
                        )
                    }
                }
        }
    }

    fun notifyCopiedMessage(message: String) {
        viewModelScope.launch {
            _snackbarEvents.emit(message)
        }
    }

    fun toggleTheme(currentlyDark: Boolean) {
        val nextMode = if (currentlyDark) AppThemeMode.LIGHT else AppThemeMode.DARK
        setThemeMode(nextMode)
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            repository.saveThemeMode(mode)
            val feedback = when (mode) {
                AppThemeMode.DARK -> "Tampilan diubah ke Tema Gelap."
                AppThemeMode.LIGHT -> "Tampilan diubah ke Tema Terang."
                AppThemeMode.SYSTEM -> "Tampilan mengikuti tema sistem."
            }
            _snackbarEvents.emit(feedback)
        }
    }

    fun openUpdateDialog() {
        _showUpdateDialog.value = true
    }

    fun dismissUpdateDialog() {
        _showUpdateDialog.value = false
    }

    fun saveVersionManifestUrl(manifestUrlInput: String) {
        viewModelScope.launch {
            val resolved = manifestUrlInput.trim().ifBlank { SheetConfigStore.DEFAULT_VERSION_MANIFEST_URL }
            appUpdateRepository.saveManifestUrl(resolved)
            _snackbarEvents.emit("URL manifest pembaruan disimpan.")
        }
    }

    fun checkForAppUpdate(manifestUrlInput: String) {
        if (_appUpdateState.value is AppUpdateUiState.Checking ||
            _appUpdateState.value is AppUpdateUiState.Downloading
        ) {
            return
        }
        viewModelScope.launch {
            val resolved = manifestUrlInput.trim().ifBlank { SheetConfigStore.DEFAULT_VERSION_MANIFEST_URL }
            appUpdateRepository.saveManifestUrl(resolved)
            _appUpdateState.value = AppUpdateUiState.Checking(appUpdateRepository.installedVersion)
            val nextState = appUpdateRepository.checkForUpdate(overrideUrl = resolved, silent = false)
            _appUpdateState.value = nextState
            if (nextState is AppUpdateUiState.UpToDate) {
                _snackbarEvents.emit(
                    "Aplikasi sudah versi terbaru (${nextState.installed.versionName})."
                )
            }
        }
    }

    fun downloadAndInstallUpdate(remote: RemoteAppVersion) {
        if (apkDownloadJob?.isActive == true) return
        apkDownloadJob = viewModelScope.launch {
            appUpdateRepository.downloadAndTriggerInstall(
                remote = remote,
                onStateChange = { updated ->
                    _appUpdateState.value = updated
                },
            )
        }
    }

    fun triggerDownloadedApkInstall(remote: RemoteAppVersion, apkFilePath: String) {
        appUpdateRepository.triggerInstall(
            remote = remote,
            apkFilePath = apkFilePath,
            onStateChange = { updated ->
                _appUpdateState.value = updated
            },
        )
    }

    fun openUnknownSourcesPermissionSettings() {
        val opened = appUpdateRepository.openInstallPermissionSettings()
        if (!opened) {
            viewModelScope.launch {
                _snackbarEvents.emit("Buka Pengaturan perangkat untuk mengizinkan instalasi dari sumber ini.")
            }
        }
    }

    fun refreshInstallPermissionAndRetryIfReady() {
        val current = _appUpdateState.value
        if (current is AppUpdateUiState.ReadyToInstall &&
            current.needsUnknownSourcesPermission &&
            appUpdateRepository.canRequestPackageInstalls()
        ) {
            triggerDownloadedApkInstall(current.remote, current.apkFilePath)
        }
    }

    fun openExternalRelease(remote: RemoteAppVersion) {
        if (!appUpdateRepository.openExternalRelease(remote)) {
            viewModelScope.launch {
                _snackbarEvents.emit("Tidak dapat membuka tautan rilis di browser.")
            }
        }
    }

    private fun scheduleDraftSave() {
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(350)
            val current = _formState.value
            repository.saveDraft(current)
            if (current.hasAnyInput) {
                _formState.update { it.copy(draftSavedAtMillis = currentTimeMillis()) }
            } else {
                _formState.update { it.copy(draftSavedAtMillis = null) }
            }
        }
    }

    private suspend fun refreshSelectedSubmission(submissionId: Long) {
        val currentSelected = _selectedSubmission.value
        if (currentSelected?.id == submissionId) {
            val latest = submissions.value.firstOrNull { it.id == submissionId }
            if (latest != null) _selectedSubmission.value = latest
        }
    }

    companion object {
        fun buildSubmissionSnackbarMessage(record: WorkPermitSubmission): String = when (record.syncStatus) {
            SyncStatus.SYNCED.name ->
                "Izin Kerja (${record.department}) berhasil terkirim ke Google Sheet."
            SyncStatus.QUEUED.name ->
                "Izin Kerja (${record.department}) masuk antrean offline & akan dikirim otomatis saat online."
            SyncStatus.FAILED.name ->
                "Izin Kerja (${record.department}) tersimpan di antrean lokal untuk dikirim ulang."
            else ->
                "Izin Kerja (${record.department}) tersimpan aman di perangkat."
        }
    }
}
