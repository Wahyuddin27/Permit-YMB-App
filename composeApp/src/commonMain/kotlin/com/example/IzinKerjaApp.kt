package com.example

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppThemeMode
import com.example.data.model.AppUpdateUiState
import com.example.data.model.WorkPermitFormOptions
import com.example.platform.PlatformContext
import com.example.platform.PlatformSystemBarThemeEffect
import com.example.platform.rememberLocationPhotoLauncher
import com.example.platform.rememberPermitImagesLauncher
import com.example.shared.generated.resources.Res
import com.example.shared.generated.resources.form_subtitle_zh
import com.example.shared.generated.resources.form_title
import com.example.shared.generated.resources.img_yoosan_header
import com.example.shared.generated.resources.splash_header_desc
import com.example.shared.generated.resources.splash_loading_label
import com.example.shared.generated.resources.tab_diagram
import com.example.shared.generated.resources.tab_form
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.SyncStatusTopBar
import com.example.ui.screens.CameraCaptureTarget
import com.example.ui.screens.DiagramScreen
import com.example.ui.screens.PermitFormScreen
import com.example.ui.screens.PlatformCameraCaptureScreen
import com.example.ui.theme.IzinKerjaTheme
import com.example.ui.viewmodel.WorkPermitViewModel
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

enum class AppCategory {
    FORM,
    DIAGRAM,
}

@Composable
fun IzinKerjaApp(
    platformContext: PlatformContext,
    viewModel: WorkPermitViewModel = viewModel { WorkPermitViewModel(platformContext) },
) {
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var selectedCategory by rememberSaveable { mutableStateOf(AppCategory.FORM) }
    var activeCameraTarget by rememberSaveable { mutableStateOf<CameraCaptureTarget?>(null) }
    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val dashboardSummary by viewModel.dashboardSummary.collectAsStateWithLifecycle()
    val sheetConfig by viewModel.sheetConfig.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isBatchSyncing by viewModel.isBatchSyncing.collectAsStateWithLifecycle()
    val lastSubmitted by viewModel.lastSubmittedRecord.collectAsStateWithLifecycle()
    val diagramState by viewModel.diagramState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val versionManifestUrl by viewModel.versionManifestUrl.collectAsStateWithLifecycle()
    val systemInDarkTheme = isSystemInDarkTheme()
    val isDarkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> systemInDarkTheme
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshInstallPermissionAndRetryIfReady()
    }

    val snackbarHostState = remember { SnackbarHostState() }

    val fallbackPermitImagesLauncher = rememberPermitImagesLauncher(
        maxItems = WorkPermitFormOptions.MAX_PERMIT_DOCS,
        onPicked = viewModel::addPermitDocuments,
    )

    val fallbackLocationImageLauncher = rememberLocationPhotoLauncher(
        onPicked = viewModel::setLocationPhoto,
    )

    LaunchedEffect(Unit) {
        if (showSplash) {
            delay(850L)
            showSplash = false
        }
    }

    LaunchedEffect(selectedCategory) {
        if (selectedCategory == AppCategory.DIAGRAM) {
            viewModel.loadDiagramStatsIfNeeded()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = msg,
                actionLabel = "OK",
                duration = SnackbarDuration.Long,
            )
        }
    }

    IzinKerjaTheme(darkTheme = isDarkTheme) {
        PlatformSystemBarThemeEffect(isDarkTheme = isDarkTheme)

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 680.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.testTag("app_snackbar_host"),
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                            actionColor = MaterialTheme.colorScheme.inversePrimary,
                        )
                    }
                },
                topBar = {
                    val hasAvailableUpdate = appUpdateState is AppUpdateUiState.UpdateAvailable ||
                        appUpdateState is AppUpdateUiState.ReadyToInstall
                    SyncStatusTopBar(
                        isOnline = isOnline,
                        isSyncing = isBatchSyncing,
                        pendingCount = dashboardSummary.pendingCount,
                        syncedCount = dashboardSummary.syncedCount,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = { viewModel.toggleTheme(isDarkTheme) },
                        hasAvailableUpdate = hasAvailableUpdate,
                        onOpenUpdateDialog = viewModel::openUpdateDialog,
                    )
                },
            bottomBar = {
                if (!useRail) {
                    val navItemColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                        ) {
                            NavigationBarItem(
                                selected = selectedCategory == AppCategory.FORM,
                                onClick = { selectedCategory = AppCategory.FORM },
                                colors = navItemColors,
                                icon = {
                                    Icon(
                                        imageVector = if (selectedCategory == AppCategory.FORM) {
                                            Icons.AutoMirrored.Filled.Assignment
                                        } else {
                                            Icons.AutoMirrored.Outlined.Assignment
                                        },
                                        contentDescription = stringResource(Res.string.tab_form),
                                    )
                                },
                                label = { Text(stringResource(Res.string.tab_form), fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier.testTag("nav_tab_form"),
                            )
                            NavigationBarItem(
                                selected = selectedCategory == AppCategory.DIAGRAM,
                                onClick = { selectedCategory = AppCategory.DIAGRAM },
                                colors = navItemColors,
                                icon = {
                                    Icon(
                                        imageVector = if (selectedCategory == AppCategory.DIAGRAM) {
                                            Icons.Filled.PieChart
                                        } else {
                                            Icons.Outlined.PieChart
                                        },
                                        contentDescription = stringResource(Res.string.tab_diagram),
                                    )
                                },
                                label = { Text(stringResource(Res.string.tab_diagram), fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier.testTag("nav_tab_diagram"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    val railItemColors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = selectedCategory == AppCategory.FORM,
                            onClick = { selectedCategory = AppCategory.FORM },
                            colors = railItemColors,
                            icon = {
                                Icon(
                                    imageVector = if (selectedCategory == AppCategory.FORM) {
                                        Icons.AutoMirrored.Filled.Assignment
                                    } else {
                                        Icons.AutoMirrored.Outlined.Assignment
                                    },
                                    contentDescription = stringResource(Res.string.tab_form),
                                )
                            },
                            label = { Text(stringResource(Res.string.tab_form), fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("nav_tab_form"),
                        )
                        NavigationRailItem(
                            selected = selectedCategory == AppCategory.DIAGRAM,
                            onClick = { selectedCategory = AppCategory.DIAGRAM },
                            colors = railItemColors,
                            icon = {
                                Icon(
                                    imageVector = if (selectedCategory == AppCategory.DIAGRAM) {
                                        Icons.Filled.PieChart
                                    } else {
                                        Icons.Outlined.PieChart
                                    },
                                    contentDescription = stringResource(Res.string.tab_diagram),
                                )
                            },
                            label = { Text(stringResource(Res.string.tab_diagram), fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("nav_tab_diagram"),
                        )
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedCategory) {
                        AppCategory.FORM -> {
                            PermitFormScreen(
                                formState = formState,
                                sheetConfig = sheetConfig,
                                isOnline = isOnline,
                                lastSubmittedRecord = lastSubmitted,
                                todayUtcMillis = viewModel::todayUtcMillis,
                                onOpenCamera = { target -> activeCameraTarget = target },
                                onSelectDepartment = viewModel::selectDepartment,
                                onUpdateSignerName = viewModel::updateSignerName,
                                onSelectPermitType = viewModel::selectPermitType,
                                onUpdatePermitTypeOther = viewModel::updatePermitTypeOther,
                                onSelectWorkLevel = viewModel::selectWorkLevel,
                                onUpdateWorkLocation = viewModel::updateWorkLocation,
                                onUpdateWorkDescription = viewModel::updateWorkDescription,
                                onSelectStartDate = viewModel::selectStartDate,
                                onSelectEndDate = viewModel::selectEndDate,
                                onAddPermitDocuments = viewModel::addPermitDocuments,
                                onRemovePermitDocument = viewModel::removePermitDocument,
                                onSetLocationPhoto = viewModel::setLocationPhoto,
                                onRemoveLocationPhoto = viewModel::removeLocationPhoto,
                                onUpdateRemarks = viewModel::updateRemarks,
                                onSubmit = viewModel::submitForm,
                                onClearForm = viewModel::clearForm,
                                onDismissSubmittedDialog = viewModel::dismissSubmittedDialog,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        AppCategory.DIAGRAM -> {
                            DiagramScreen(
                                diagramState = diagramState,
                                isOnline = isOnline,
                                onRefresh = viewModel::refreshDiagramStats,
                                onCopyText = { _, confirmation ->
                                    viewModel.notifyCopiedMessage(confirmation)
                                },
                                onBackToForm = { selectedCategory = AppCategory.FORM },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }

        activeCameraTarget?.let { target ->
            PlatformCameraCaptureScreen(
                target = target,
                platformContext = platformContext,
                onPhotoConfirmed = { photo ->
                    when (target) {
                        CameraCaptureTarget.PERMIT_DOCUMENT -> viewModel.addCapturedPermitDocument(photo)
                        CameraCaptureTarget.LOCATION_PHOTO -> viewModel.setCapturedLocationPhoto(photo)
                    }
                    activeCameraTarget = null
                },
                onFallbackToGallery = {
                    val fallbackTarget = target
                    activeCameraTarget = null
                    when (fallbackTarget) {
                        CameraCaptureTarget.PERMIT_DOCUMENT -> fallbackPermitImagesLauncher()
                        CameraCaptureTarget.LOCATION_PHOTO -> fallbackLocationImageLauncher()
                    }
                },
                onClose = { activeCameraTarget = null },
            )
        }

        if (showUpdateDialog) {
            AppUpdateDialog(
                updateState = appUpdateState,
                savedManifestUrl = versionManifestUrl,
                supportsInAppApkInstall = viewModel.supportsInAppApkInstall,
                onSaveManifestUrl = viewModel::saveVersionManifestUrl,
                onCheckUpdate = viewModel::checkForAppUpdate,
                onDownloadAndInstall = viewModel::downloadAndInstallUpdate,
                onTriggerInstaller = viewModel::triggerDownloadedApkInstall,
                onOpenPermissionSettings = viewModel::openUnknownSourcesPermissionSettings,
                onOpenExternalRelease = viewModel::openExternalRelease,
                onCopiedTemplate = {
                    viewModel.notifyCopiedMessage("Contoh format version.json disalin ke clipboard.")
                },
                onDismiss = viewModel::dismissUpdateDialog,
            )
        }

        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(),
        ) {
            BrandedSplashScreen()
        }
    }
    }
}

@Composable
fun BrandedSplashScreen(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp)
            .testTag("splash_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Image(
                    painter = painterResource(Res.drawable.img_yoosan_header),
                    contentDescription = stringResource(Res.string.splash_header_desc),
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                        .testTag("splash_header_image"),
                )
            }
            Spacer(modifier = Modifier.height(22.dp))
            HorizontalDivider(
                modifier = Modifier.width(56.dp),
                thickness = 2.dp,
                color = MaterialTheme.colorScheme.secondary,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(Res.string.form_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(Res.string.form_subtitle_zh),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .width(168.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(Res.string.splash_loading_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
