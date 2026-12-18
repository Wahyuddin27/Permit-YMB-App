package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.LocalAttachmentStorage
import com.example.data.local.SheetConfigStore
import com.example.data.model.AppThemeMode
import com.example.data.model.AppUpdateUiState
import com.example.data.model.AppVersionComparator
import com.example.data.model.LocalAttachment
import com.example.data.model.RemoteAppVersion
import com.example.data.model.SheetSyncConfig
import com.example.data.model.SignerNameAggregator
import com.example.data.model.SyncStatus
import com.example.data.model.WorkPermitFormOptions
import com.example.data.model.WorkPermitFormState
import com.example.data.model.WorkPermitSubmission
import com.example.data.model.WorkPermitValidator
import com.example.data.remote.AppsScriptHttpException
import com.example.data.remote.AppsScriptResponse
import com.example.data.remote.AppsScriptSyncClient
import com.example.data.remote.AppsScriptTemplate
import com.example.data.remote.ChartCategoryCount
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.PermanentSyncException
import com.example.data.remote.RetryBackoffPolicy
import com.example.data.remote.SheetStatsResponse
import com.example.data.remote.SheetSubmissionPayload
import com.example.data.repository.WorkPermitRepository
import com.example.platform.InstalledAppVersion
import com.example.platform.PlatformContext
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.SyncStatusTopBar
import com.example.ui.screens.DiagramScreen
import com.example.ui.screens.PermitFormScreen
import com.example.ui.theme.IzinKerjaTheme
import com.example.ui.viewmodel.DiagramUiState
import com.example.ui.viewmodel.WorkPermitViewModel
import java.net.SocketTimeoutException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Permit YMB App", appName)
  }

  @Test
  fun `work permit resolved type formats custom other option`() {
    val submission = WorkPermitSubmission(
      department = "Konstruksi 1",
      signerName = "Budi",
      permitType = WorkPermitFormOptions.PERMIT_TYPE_OTHER,
      permitTypeOther = "Pekerjaan Las Bawah Air",
      workLevel = "Tingkat 1",
      workLocation = "Dermaga",
      workDescription = "Pengelasan pipa",
      startDateMillis = 1000L,
      startDateFormatted = "01 / 12 / 2026",
      endDateMillis = 2000L,
      endDateFormatted = "02 / 12 / 2026",
      permitDocumentsJson = "[]",
      locationPhotoJson = "",
    )
    assertEquals("Yang lain: Pekerjaan Las Bawah Air", submission.resolvedPermitType)
  }

  @Test
  fun `validator flags all missing required fields on blank form`() {
    val emptyState = WorkPermitFormState()
    val errors = WorkPermitValidator.validateAll(emptyState)

    assertTrue(errors.hasErrors)
    assertNotNull(errors.departmentError)
    assertNotNull(errors.signerNameError)
    assertNotNull(errors.permitTypeError)
    assertNotNull(errors.workLevelError)
    assertNotNull(errors.workLocationError)
    assertNotNull(errors.workDescriptionError)
    assertNotNull(errors.startDateError)
    assertNotNull(errors.endDateError)
    assertNotNull(errors.permitDocsError)
    assertNotNull(errors.locationPhotoError)
    assertEquals(0, WorkPermitValidator.firstErrorSectionOffset(errors))
    assertEquals(10, WorkPermitValidator.missingFieldLabels(emptyState).size)
  }

  @Test
  fun `validator enforces custom permit type and valid date range`() {
    val doc = LocalAttachment("1", "izin.jpg", "image/jpeg", 1024L, "/tmp/izin.jpg")
    val photo = LocalAttachment("2", "lokasi.jpg", "image/jpeg", 1024L, "/tmp/lokasi.jpg")

    val invalidOtherAndDates = WorkPermitFormState(
      department = "Konstruksi 1",
      signerName = "Budi Santoso",
      permitType = WorkPermitFormOptions.PERMIT_TYPE_OTHER,
      permitTypeOther = "   ",
      workLevel = "Tingkat 1",
      workLocation = "Area Gudang",
      workDescription = "Pemasangan scaffolding",
      startDateMillis = 2_000L,
      startDateFormatted = "02 / 12 / 2026",
      endDateMillis = 1_000L,
      endDateFormatted = "01 / 12 / 2026",
      permitDocuments = listOf(doc),
      locationPhoto = photo,
      remarks = "",
    )

    val invalidErrors = WorkPermitValidator.validateAll(invalidOtherAndDates)
    assertTrue(invalidErrors.hasErrors)
    assertNotNull(invalidErrors.permitTypeOtherError)
    assertNotNull(invalidErrors.endDateError)
    assertFalse(invalidOtherAndDates.isAllRequiredValid)
    assertEquals(2, WorkPermitValidator.firstErrorSectionOffset(invalidErrors))

    val validComplete = invalidOtherAndDates.copy(
      permitTypeOther = "Izin Kerja Malam",
      endDateMillis = 3_000L,
      endDateFormatted = "03 / 12 / 2026",
    )

    val validErrors = WorkPermitValidator.validateAll(validComplete)
    assertFalse(validErrors.hasErrors)
    assertNull(WorkPermitValidator.firstErrorSectionOffset(validErrors))
    assertTrue(validComplete.isAllRequiredValid)
    assertEquals(10, validComplete.completedRequiredCount)
  }

  @Test
  fun `scrollable form displays validation errors and blocks submit when required fields are empty`() {
    var submitAttempted = false
    composeTestRule.setContent {
      IzinKerjaTheme {
        PermitFormScreen(
          formState = WorkPermitFormState(
            errors = WorkPermitValidator.validateAll(WorkPermitFormState())
          ),
          sheetConfig = SheetSyncConfig(),
          isOnline = true,
          lastSubmittedRecord = null,
          todayUtcMillis = { 1000L },
          onOpenCamera = {},
          onSelectDepartment = {},
          onUpdateSignerName = {},
          onSelectPermitType = {},
          onUpdatePermitTypeOther = {},
          onSelectWorkLevel = {},
          onUpdateWorkLocation = {},
          onUpdateWorkDescription = {},
          onSelectStartDate = {},
          onSelectEndDate = {},
          onAddPermitDocuments = {},
          onRemovePermitDocument = {},
          onSetLocationPhoto = {},
          onRemoveLocationPhoto = {},
          onUpdateRemarks = {},
          onSubmit = { submitAttempted = true },
          onClearForm = {},
          onDismissSubmittedDialog = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("permit_form_list")
      .performScrollToNode(hasTestTag("submit_button"))
    composeTestRule.onNodeWithTag("submit_button").performClick()
    composeTestRule.waitForIdle()

    assertTrue(submitAttempted)
    composeTestRule.onNodeWithTag("permit_form_list")
      .performScrollToNode(hasText("Pilih salah satu departemen"))
    composeTestRule.onNodeWithText("Pilih salah satu departemen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("permit_form_list")
      .performScrollToNode(hasText("Nama penandatangan wajib diisi"))
    composeTestRule.onNodeWithText("Nama penandatangan wajib diisi").assertIsDisplayed()
  }

  @Test
  fun `top bar renders custom orange credit subtitle without top-right indicator pill`() {
    composeTestRule.setContent {
      IzinKerjaTheme {
        SyncStatusTopBar(
          isOnline = false,
          isSyncing = false,
          pendingCount = 2,
          syncedCount = 5,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("top_bar_sync_subtitle").assertIsDisplayed()
    composeTestRule.onNodeWithText("Developed by YMB HSE - Document Control").assertIsDisplayed()
    composeTestRule.onNodeWithTag("top_bar_sync_indicator").assertDoesNotExist()
  }

  @Test
  fun `top bar renders theme toggle button and invokes callback on click`() {
    var toggledCount = 0
    composeTestRule.setContent {
      val darkThemeState = androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(false)
      }
      IzinKerjaTheme(darkTheme = darkThemeState.value) {
        SyncStatusTopBar(
          isDarkTheme = darkThemeState.value,
          onToggleTheme = {
            toggledCount++
            darkThemeState.value = !darkThemeState.value
          },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("theme_toggle_button").assertIsDisplayed()
    composeTestRule.onNodeWithText("Terang").assertIsDisplayed()
    composeTestRule.onNodeWithTag("theme_toggle_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, toggledCount)
    composeTestRule.onNodeWithText("Gelap").assertIsDisplayed()
  }

  @Test
  fun `sheet config store persists dark and light theme modes`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = SheetConfigStore(PlatformContext(context))
    assertEquals(AppThemeMode.SYSTEM, store.getThemeMode())

    store.saveThemeMode(AppThemeMode.DARK)
    assertEquals(AppThemeMode.DARK, store.getThemeMode())

    store.saveThemeMode(AppThemeMode.LIGHT)
    assertEquals(AppThemeMode.LIGHT, store.getThemeMode())
  }

  @Test
  fun `room dao tracks pending and synced counts accurately`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder<AppDatabase>(context)
      .allowMainThreadQueries()
      .build()
    try {
      val dao = db.workPermitDao()
      val queuedEntry = WorkPermitSubmission(
        department = "Konstruksi 2",
        signerName = "Andi",
        permitType = "Pekerjaan Panas",
        workLevel = "Tingkat 2",
        workLocation = "Area Tangki",
        workDescription = "Pengelasan pipa",
        startDateMillis = 1000L,
        startDateFormatted = "25 / 11 / 2026",
        endDateMillis = 2000L,
        endDateFormatted = "26 / 11 / 2026",
        permitDocumentsJson = "[]",
        locationPhotoJson = "",
        syncStatus = SyncStatus.QUEUED.name,
        syncMessage = "Offline",
      )

      val insertedId = dao.insert(queuedEntry)
      assertEquals(1, dao.observeTotalCount().first())
      assertEquals(1, dao.observePendingCount(SyncStatus.SYNCED.name).first())
      assertEquals(0, dao.observeSyncedCount(SyncStatus.SYNCED.name).first())

      dao.updateSyncResult(
        id = insertedId,
        status = SyncStatus.SYNCED.name,
        message = "Masuk ke Google Sheet",
        rowTimestamp = "25/11/2026 16:50:00",
        retryCount = 0,
        lastSyncAttemptMillis = 12345L,
      )

      val remaining = dao.getByStatuses(listOf(SyncStatus.QUEUED.name, SyncStatus.FAILED.name))
      assertTrue(remaining.isEmpty())
      assertEquals(0, dao.observePendingCount(SyncStatus.SYNCED.name).first())
      assertEquals(1, dao.observeSyncedCount(SyncStatus.SYNCED.name).first())
    } finally {
      db.close()
    }
  }

  @Test
  fun `sheet config store defaults to deployed apps script endpoint`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = com.example.data.local.SheetConfigStore(PlatformContext(context))
    val config = store.getConfig()
    assertEquals(
      "https://script.google.com/macros/s/AKfycbxjuNE45Qp2crOh-so-Xh6i6Io1xV2YYnq7zJzviYL-BMgEY5aCLP9ch-AJcqIYnIRP/exec",
      config.appsScriptUrl,
    )
    assertTrue(config.autoSyncOnSubmit)
    assertTrue(config.uploadFilesToOwnerDrive)
  }

  @Test
  fun `submission snackbar message differentiates sent and queued states`() {
    val base = WorkPermitSubmission(
      department = "Konstruksi 1",
      signerName = "Budi",
      permitType = "Pekerjaan Panas",
      workLevel = "Tingkat 1",
      workLocation = "Gudang",
      workDescription = "Pengelasan",
      startDateMillis = 1000L,
      startDateFormatted = "25 / 11 / 2026",
      endDateMillis = 2000L,
      endDateFormatted = "26 / 11 / 2026",
      permitDocumentsJson = "[]",
      locationPhotoJson = "",
    )

    val sentMsg = WorkPermitViewModel.buildSubmissionSnackbarMessage(
      base.copy(syncStatus = SyncStatus.SYNCED.name)
    )
    assertTrue(sentMsg.contains("berhasil terkirim"))

    val queuedMsg = WorkPermitViewModel.buildSubmissionSnackbarMessage(
      base.copy(syncStatus = SyncStatus.QUEUED.name)
    )
    assertTrue(queuedMsg.contains("antrean offline"))
  }

  @Test
  fun `branded splash screen renders custom header image and title`() {
    composeTestRule.setContent {
      IzinKerjaTheme {
        BrandedSplashScreen()
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("splash_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_header_image").assertIsDisplayed()
    composeTestRule.onNodeWithText("REKAPAN CATATAN IZIN KERJA").assertIsDisplayed()
  }

  @Test
  fun `retry backoff policy computes exponential delays with cap and transient classification`() {
    assertEquals(0L, RetryBackoffPolicy.computeDelayMillis(0))
    assertEquals(5_000L, RetryBackoffPolicy.computeDelayMillis(1))
    assertEquals(10_000L, RetryBackoffPolicy.computeDelayMillis(2))
    assertEquals(20_000L, RetryBackoffPolicy.computeDelayMillis(3))
    assertEquals(40_000L, RetryBackoffPolicy.computeDelayMillis(4))
    assertEquals(80_000L, RetryBackoffPolicy.computeDelayMillis(5))
    assertEquals(160_000L, RetryBackoffPolicy.computeDelayMillis(6))
    assertEquals(300_000L, RetryBackoffPolicy.computeDelayMillis(7))
    assertEquals(6_000L, RetryBackoffPolicy.computeDelayMillis(1, jitterFactor = 1.0))
    assertEquals(4_000L, RetryBackoffPolicy.computeDelayMillis(1, jitterFactor = -1.0))

    assertTrue(RetryBackoffPolicy.isTransientFailure(SocketTimeoutException("timeout")))
    assertTrue(RetryBackoffPolicy.isTransientFailure(AppsScriptHttpException(503, "Service Unavailable")))
    assertTrue(RetryBackoffPolicy.isTransientFailure(AppsScriptHttpException(429, "Too Many Requests")))
    assertFalse(RetryBackoffPolicy.isTransientFailure(AppsScriptHttpException(400, "Bad Request")))
    assertFalse(RetryBackoffPolicy.isTransientFailure(PermanentSyncException("Login required")))
  }

  @Test
  fun `repository respects exponential backoff window before retrying failed upload`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder<AppDatabase>(context)
      .allowMainThreadQueries()
      .build()
    var fakeNowMillis = 100_000L
    val fakeOnlineFlow = MutableStateFlow(true)
    val fakeNetworkMonitor = object : NetworkMonitor(PlatformContext(context)) {
      override val isOnline: StateFlow<Boolean> = fakeOnlineFlow
      override fun isCurrentlyOnline(): Boolean = fakeOnlineFlow.value
    }

    var callCount = 0
    val fakeSyncClient = object : AppsScriptSyncClient() {
      override suspend fun submitToSheet(
        webAppUrl: String,
        payload: SheetSubmissionPayload,
      ): Result<AppsScriptResponse> {
        callCount++
        return if (callCount == 1) {
          Result.failure(SocketTimeoutException("Unstable network"))
        } else {
          Result.success(
            AppsScriptResponse(
              status = "success",
              message = "Masuk ke Google Sheet",
              timestamp = payload.submittedAt,
            )
          )
        }
      }
    }

    try {
      val dao = db.workPermitDao()
      val repository = WorkPermitRepository(
        dao = dao,
        attachmentStorage = LocalAttachmentStorage(PlatformContext(context)),
        configStore = SheetConfigStore(PlatformContext(context)),
        syncClient = fakeSyncClient,
        networkMonitor = fakeNetworkMonitor,
        nowProvider = { fakeNowMillis },
        jitterProvider = { 0.0 },
      )

      val insertedId = dao.insert(
        WorkPermitSubmission(
          department = "Konstruksi 1",
          signerName = "Budi",
          permitType = "Pekerjaan Panas",
          workLevel = "Tingkat 1",
          workLocation = "Gudang",
          workDescription = "Pengelasan",
          startDateMillis = 1000L,
          startDateFormatted = "25 / 11 / 2026",
          endDateMillis = 2000L,
          endDateFormatted = "26 / 11 / 2026",
          permitDocumentsJson = "[]",
          locationPhotoJson = "",
          syncStatus = SyncStatus.QUEUED.name,
        )
      )

      // 1st attempt fails transiently -> FAILED with retryCount=1 and 5s backoff
      val firstBatch = repository.syncPendingWithBackoff()
      assertEquals(0, firstBatch.successCount)
      assertEquals(1, firstBatch.failCount)
      assertEquals(5_000L, firstBatch.nextRetryDelayMillis)
      val afterFail = dao.getById(insertedId)!!
      assertEquals(SyncStatus.FAILED.name, afterFail.syncStatus)
      assertEquals(1, afterFail.retryCount)

      // Retry before 5s backoff expires -> skipped with 3s remaining
      fakeNowMillis += 2_000L
      val skippedBatch = repository.syncPendingWithBackoff()
      assertEquals(0, skippedBatch.successCount)
      assertEquals(1, skippedBatch.skippedByBackoffCount)
      assertEquals(3_000L, skippedBatch.nextRetryDelayMillis)
      assertEquals(1, callCount)

      // Advance past 5s backoff -> retry succeeds and resets retryCount
      fakeNowMillis += 3_000L
      val successBatch = repository.syncPendingWithBackoff()
      assertEquals(1, successBatch.successCount)
      assertEquals(0, successBatch.failCount)
      assertNull(successBatch.nextRetryDelayMillis)
      assertEquals(2, callCount)

      val afterSuccess = dao.getById(insertedId)!!
      assertEquals(SyncStatus.SYNCED.name, afterSuccess.syncStatus)
      assertEquals(0, afterSuccess.retryCount)
    } finally {
      fakeNetworkMonitor.unregister()
      db.close()
    }
  }

  @Test
  fun `diagram screen renders Google Forms style pie chart and department legend`() {
    val stats = SheetStatsResponse(
      status = "ok",
      sheetName = "Form_Responses 1",
      totalResponses = 943,
      departemenCounts = listOf(
        ChartCategoryCount("Perawatan Konstruksi", 331),
        ChartCategoryCount("Konstruksi 1", 255),
        ChartCategoryCount("Konstruksi 2", 174),
        ChartCategoryCount("Konstruksi 3", 158),
        ChartCategoryCount("[ IELT ] Instalasi Elektrik", 25),
      ),
      updatedAt = "26/11/2026 15:45:00",
    )

    composeTestRule.setContent {
      IzinKerjaTheme {
        DiagramScreen(
          diagramState = DiagramUiState.Success(stats),
          isOnline = true,
          onRefresh = {},
          onCopyText = { _, _ -> },
          onBackToForm = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chart_card_departemen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chart_card_departemen_canvas").assertIsDisplayed()
    composeTestRule.onNodeWithText("Departemen").assertIsDisplayed()
    composeTestRule.onNodeWithText("943 jawaban").assertIsDisplayed()
    composeTestRule.onNodeWithText("Perawatan Konstruksi").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Konstruksi 1").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `diagram screen prompts Apps Script update when doGet lacks stats payload`() {
    composeTestRule.setContent {
      IzinKerjaTheme {
        DiagramScreen(
          diagramState = DiagramUiState.ScriptUpdateRequired(
            message = "Endpoint aktif namun doGet belum mengembalikan data diagram.",
            scriptCode = AppsScriptTemplate.CODE_GS,
          ),
          isOnline = true,
          onRefresh = {},
          onCopyText = { _, _ -> },
          onBackToForm = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("diagram_script_update_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("copy_apps_script_button").assertIsDisplayed()
  }

  @Test
  fun `signer name aggregator merges similar spellings and maps blanks to Unknown`() {
    val raw = listOf(
      ChartCategoryCount("Budi Santoso", 5),
      ChartCategoryCount("budi  santoso", 2),
      ChartCategoryCount("BudiSantoso", 1),
      ChartCategoryCount("Budi Santso", 1),
      ChartCategoryCount("Santoso Budi", 1),
      ChartCategoryCount("Muhammad Arif", 3),
      ChartCategoryCount("Muhamad Arif", 2),
      ChartCategoryCount("Hendra", 2),
      ChartCategoryCount("Hendri", 1),
      ChartCategoryCount("", 2),
      ChartCategoryCount("   ", 1),
      ChartCategoryCount("-", 1),
    )

    val merged = SignerNameAggregator.aggregate(raw, totalResponses = 22)

    val budi = merged.firstOrNull { it.label == "Budi Santoso" }
    assertNotNull(budi)
    assertEquals(10, budi!!.count)
    assertEquals(5, budi.mergedVariants.size)

    val arif = merged.firstOrNull { it.label == "Muhammad Arif" }
    assertNotNull(arif)
    assertEquals(5, arif!!.count)

    // Short distinct names must stay separate
    assertEquals(2, merged.first { it.label == "Hendra" }.count)
    assertEquals(1, merged.first { it.label == "Hendri" }.count)

    // Empty / whitespace / "-" entries become Unknown
    val unknown = merged.firstOrNull { it.label == "Unknown" }
    assertNotNull(unknown)
    assertEquals(4, unknown!!.count)

    // Numbered locations with different numbers stay separate while case variants merge
    val locations = SignerNameAggregator.aggregate(
      listOf(
        ChartCategoryCount("Jembatan 10", 3),
        ChartCategoryCount("Jembatan 11", 2),
        ChartCategoryCount("Qkm", 4),
        ChartCategoryCount("QKM", 3),
      ),
      totalResponses = 12,
    )
    assertEquals(3, locations.first { it.label == "Jembatan 10" }.count)
    assertEquals(2, locations.first { it.label == "Jembatan 11" }.count)
    assertEquals(7, locations.first { it.label == "Qkm" || it.label == "QKM" }.count)
  }

  @Test
  fun `diagram screen renders merged signer pie chart and Unknown category`() {
    val stats = SheetStatsResponse(
      status = "ok",
      sheetName = "Form Responses 1",
      totalResponses = 10,
      departemenCounts = listOf(
        ChartCategoryCount("Konstruksi 1", 10),
      ),
      namaPenandatanganCounts = listOf(
        ChartCategoryCount("Budi Santoso", 4),
        ChartCategoryCount("budi santoso", 2),
        ChartCategoryCount("BudiSantoso", 1),
        ChartCategoryCount("", 3),
      ),
      updatedAt = "18/12/2026 15:00:00",
    )

    composeTestRule.setContent {
      IzinKerjaTheme {
        DiagramScreen(
          diagramState = DiagramUiState.Success(stats),
          isOnline = true,
          onRefresh = {},
          onCopyText = { _, _ -> },
          onBackToForm = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("diagram_list")
      .performScrollToNode(hasTestTag("chart_card_nama_penandatangan"))
    composeTestRule.onNodeWithTag("chart_card_nama_penandatangan").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chart_card_nama_penandatangan_canvas").assertIsDisplayed()
    composeTestRule.onNodeWithText("Nama Penandatangan").assertIsDisplayed()
    composeTestRule.onNodeWithText("Budi Santoso").assertIsDisplayed()
    composeTestRule.onNodeWithText("Gabungan 3 penulisan serupa").assertIsDisplayed()
    composeTestRule.onNodeWithText("Unknown").assertIsDisplayed()
  }

  @Test
  fun `diagram screen collapses long signer list and expands on Tampilkan click plus renders location chart`() {
    val stats = SheetStatsResponse(
      status = "ok",
      sheetName = "Form Responses 1",
      totalResponses = 28,
      departemenCounts = listOf(ChartCategoryCount("Konstruksi 1", 28)),
      namaPenandatanganCounts = listOf(
        ChartCategoryCount("Sainal", 7),
        ChartCategoryCount("Fadil Rahmat", 6),
        ChartCategoryCount("Chaeril Fitra", 5),
        ChartCategoryCount("Iknul", 4),
        ChartCategoryCount("Alfirman", 3),
        ChartCategoryCount("Suhardi Hasmin", 2),
        ChartCategoryCount("", 1),
      ),
      lokasiPekerjaanCounts = listOf(
        ChartCategoryCount("Area DSS", 10),
        ChartCategoryCount("area dss", 5),
        ChartCategoryCount("Gudang 9", 8),
        ChartCategoryCount("", 5),
      ),
      updatedAt = "18/12/2026 15:10:00",
    )

    composeTestRule.setContent {
      IzinKerjaTheme {
        DiagramScreen(
          diagramState = DiagramUiState.Success(stats),
          isOnline = true,
          onRefresh = {},
          onCopyText = { _, _ -> },
          onBackToForm = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("diagram_list")
      .performScrollToNode(hasTestTag("chart_card_nama_penandatangan_toggle_expand"))
    composeTestRule.onNodeWithText("Sainal").assertIsDisplayed()
    composeTestRule.onNodeWithText("Tampilkan semua (7)").assertIsDisplayed()
    composeTestRule.onNodeWithText("Suhardi Hasmin").assertDoesNotExist()

    composeTestRule.onNodeWithTag("chart_card_nama_penandatangan_toggle_expand").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("diagram_list")
      .performScrollToNode(hasText("Suhardi Hasmin"))
    composeTestRule.onNodeWithText("Suhardi Hasmin").assertIsDisplayed()
    composeTestRule.onNodeWithTag("diagram_list")
      .performScrollToNode(hasText("Ringkas daftar"))
    composeTestRule.onNodeWithText("Ringkas daftar").assertIsDisplayed()

    composeTestRule.onNodeWithTag("diagram_list")
      .performScrollToNode(hasTestTag("chart_card_lokasi_pekerjaan"))
    composeTestRule.onNodeWithTag("chart_card_lokasi_pekerjaan").assertIsDisplayed()
    composeTestRule.onNodeWithText("Lokasi Pekerjaan").assertIsDisplayed()
    composeTestRule.onNodeWithText("Area DSS").assertIsDisplayed()
    composeTestRule.onNodeWithText("Gudang 9").assertIsDisplayed()
  }

  @Test
  fun `apps script template includes signer and location counts with Unknown handling`() {
    assertTrue(AppsScriptTemplate.CODE_GS.contains("namaPenandatanganCounts"))
    assertTrue(AppsScriptTemplate.CODE_GS.contains("lokasiPekerjaanCounts"))
    assertTrue(AppsScriptTemplate.CODE_GS.contains("\"Unknown\""))
  }

  @Test
  fun `aggregator handles mixed Chinese location names and real signer duplicates`() {
    val mergedSigners = SignerNameAggregator.aggregate(
      listOf(
        ChartCategoryCount("Fadil rahmat irfani", 58),
        ChartCategoryCount("FADIL RAHMAT IRFANI", 20),
        ChartCategoryCount("chaeril fitra", 27),
        ChartCategoryCount("CHAERIL FITRA", 16),
        ChartCategoryCount("Chaeril Fitra", 4),
        ChartCategoryCount("Agustinus duma'", 28),
        ChartCategoryCount("Agustinus duma", 3),
        ChartCategoryCount("Unknown", 123),
      ),
      totalResponses = 279,
    )
    assertEquals(78, mergedSigners.first { it.label.equals("Fadil rahmat irfani", ignoreCase = true) }.count)
    assertEquals(47, mergedSigners.first { it.label.equals("Chaeril Fitra", ignoreCase = true) }.count)
    assertEquals(31, mergedSigners.first { it.label.startsWith("Agustinus duma", ignoreCase = true) }.count)
    assertEquals(123, mergedSigners.first { it.label == "Unknown" }.count)

    val mergedLocations = SignerNameAggregator.aggregate(
      listOf(
        ChartCategoryCount("IMIP 5 - XMI DSS 鑫恒炼钢", 22),
        ChartCategoryCount("imip 5 xmi dss 鑫恒炼钢", 3),
        ChartCategoryCount("PT. QKM", 58),
        ChartCategoryCount("PT QKM", 12),
      ),
      totalResponses = 95,
    )
    assertEquals(25, mergedLocations.first { it.label.contains("鑫恒炼钢") }.count)
    assertEquals(70, mergedLocations.first { it.label.contains("QKM", ignoreCase = true) }.count)
  }

  @Test
  fun `app version comparator detects newer versionCode and semver while blocking downgrades`() {
    val installed = InstalledAppVersion(versionCode = 1, versionName = "1.0.0")
    val newerBuild = RemoteAppVersion(
      versionCode = 2,
      versionName = "1.0.1",
      apkUrl = "https://github.com/org/repo/releases/download/v1.0.1/app.apk",
    )
    val sameBuildNewerSemver = RemoteAppVersion(
      versionCode = 1,
      versionName = "1.1.0",
      apkUrl = "https://github.com/org/repo/releases/download/v1.1.0/app.apk",
    )
    val olderBuild = RemoteAppVersion(
      versionCode = 1,
      versionName = "1.0.0",
      apkUrl = "https://github.com/org/repo/releases/download/v1.0.0/app.apk",
    )

    assertTrue(AppVersionComparator.isUpdateAvailable(installed, newerBuild))
    assertTrue(AppVersionComparator.isUpdateAvailable(installed, sameBuildNewerSemver))
    assertFalse(AppVersionComparator.isUpdateAvailable(installed, olderBuild))
    assertFalse(
      AppVersionComparator.isUpdateAvailable(
        InstalledAppVersion(versionCode = 5, versionName = "2.0"),
        newerBuild,
      )
    )
  }

  @Test
  fun `sheet config store defaults and persists version manifest url`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = SheetConfigStore(PlatformContext(context))
    assertEquals(
      "https://raw.githubusercontent.com/Wahyuddin27/Permit-YMB-App/refs/heads/main/version.json",
      store.getVersionManifestUrl(),
    )

    val customUrl = "https://github.com/ymb-hse/permit-app/releases/latest/download/version.json"
    store.saveVersionManifestUrl(customUrl)
    assertEquals(customUrl, store.getVersionManifestUrl())
  }

  @Test
  fun `app update dialog renders available update and ready-to-install system prompt`() {
    val installed = InstalledAppVersion(versionCode = 1, versionName = "1.0")
    val remote = RemoteAppVersion(
      versionCode = 2,
      versionName = "1.1.0",
      apkUrl = "https://github.com/ymb-hse/permit-app/releases/download/v1.1.0/permit.apk",
      releaseNotes = "Perbaikan diagram penandatangan dan optimasi sinkronisasi.",
    )
    var downloadClicked = false

    composeTestRule.setContent {
      IzinKerjaTheme {
        AppUpdateDialog(
          updateState = AppUpdateUiState.UpdateAvailable(installed = installed, remote = remote),
          savedManifestUrl = SheetConfigStore.DEFAULT_VERSION_MANIFEST_URL,
          supportsInAppApkInstall = true,
          onSaveManifestUrl = {},
          onCheckUpdate = {},
          onDownloadAndInstall = { downloadClicked = true },
          onTriggerInstaller = { _, _ -> },
          onOpenPermissionSettings = {},
          onOpenExternalRelease = {},
          onCopiedTemplate = {},
          onDismiss = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("app_update_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_available_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("save_update_manifest_url_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("download_install_apk_button").performClick()
    assertTrue(downloadClicked)
  }
}
