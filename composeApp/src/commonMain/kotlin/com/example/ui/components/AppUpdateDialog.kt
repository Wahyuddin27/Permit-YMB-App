package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AttachmentFormatters
import com.example.data.local.SheetConfigStore
import com.example.data.model.AppUpdateUiState
import com.example.data.model.RemoteAppVersion
import com.example.data.remote.VersionManifestTemplate
import com.example.platform.InstalledAppVersion
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.StatusErrorBg
import com.example.ui.theme.StatusErrorText
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingText
import com.example.ui.theme.StatusSyncedBg
import com.example.ui.theme.StatusSyncedText

@Suppress("DEPRECATION")
@Composable
fun AppUpdateDialog(
    updateState: AppUpdateUiState,
    savedManifestUrl: String,
    supportsInAppApkInstall: Boolean,
    onSaveManifestUrl: (String) -> Unit,
    onCheckUpdate: (String) -> Unit,
    onDownloadAndInstall: (RemoteAppVersion) -> Unit,
    onTriggerInstaller: (RemoteAppVersion, String) -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onOpenExternalRelease: (RemoteAppVersion) -> Unit,
    onCopiedTemplate: () -> Unit,
    onDismiss: () -> Unit,
) {
    var manifestUrlInput by rememberSaveable(savedManifestUrl) {
        mutableStateOf(savedManifestUrl.ifBlank { SheetConfigStore.DEFAULT_VERSION_MANIFEST_URL })
    }
    val clipboardManager = LocalClipboardManager.current
    val installed: InstalledAppVersion = when (updateState) {
        is AppUpdateUiState.Idle -> updateState.installed
        is AppUpdateUiState.Checking -> updateState.installed
        is AppUpdateUiState.UpToDate -> updateState.installed
        is AppUpdateUiState.UpdateAvailable -> updateState.installed
        is AppUpdateUiState.Downloading -> updateState.installed
        is AppUpdateUiState.ReadyToInstall -> updateState.installed
        is AppUpdateUiState.Error -> updateState.installed
    }

    val isBusy = updateState is AppUpdateUiState.Checking || updateState is AppUpdateUiState.Downloading

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        modifier = Modifier.testTag("app_update_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp),
            )
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Pembaruan Aplikasi",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = "Versi terpasang: v${installed.versionName} (Build ${installed.versionCode})",
                        style = MonoTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = manifestUrlInput,
                    onValueChange = { manifestUrlInput = it },
                    enabled = !isBusy,
                    label = { Text("URL version.json (GitHub / Firebase)") },
                    placeholder = { Text(SheetConfigStore.DEFAULT_VERSION_MANIFEST_URL) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_manifest_url_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            val resolved = manifestUrlInput.trim()
                                .ifBlank { SheetConfigStore.DEFAULT_VERSION_MANIFEST_URL }
                            manifestUrlInput = resolved
                            onSaveManifestUrl(resolved)
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("save_update_manifest_url_button"),
                    ) {
                        Text(
                            text = "Simpan URL",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }

                    if (manifestUrlInput.trim() != SheetConfigStore.DEFAULT_VERSION_MANIFEST_URL) {
                        TextButton(
                            onClick = {
                                manifestUrlInput = SheetConfigStore.DEFAULT_VERSION_MANIFEST_URL
                                onSaveManifestUrl(SheetConfigStore.DEFAULT_VERSION_MANIFEST_URL)
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("reset_default_manifest_url_button"),
                        ) {
                            Text(
                                text = "Default",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(VersionManifestTemplate.SAMPLE_JSON))
                            onCopiedTemplate()
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("copy_version_json_template_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Salin contoh JSON",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                when (updateState) {
                    is AppUpdateUiState.Idle -> {
                        Text(
                            text = if (updateState.hasManifestUrl) {
                                "Ketuk Cek Pembaruan untuk memeriksa rilis APK terbaru."
                            } else {
                                "Masukkan tautan HTTPS file version.json dari GitHub Releases atau Firebase Hosting/Storage lalu ketuk Cek Pembaruan."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    is AppUpdateUiState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "Memeriksa version.json...",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    is AppUpdateUiState.UpToDate -> {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = StatusSyncedBg,
                            border = BorderStroke(1.dp, StatusSyncedText.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusSyncedText,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "Anda sudah menggunakan versi terbaru (v${updateState.latestChecked.versionName}).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusSyncedText,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    is AppUpdateUiState.UpdateAvailable -> {
                        val remote = updateState.remote
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_available_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Versi baru tersedia: v${remote.versionName} (Build ${remote.versionCode})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (remote.resolvedReleaseNotes.isNotBlank()) {
                                    Text(
                                        text = remote.resolvedReleaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = "APK akan diunduh lalu installer sistem terbuka. Tekan Install / Update untuk melanjutkan (Android memblokir instal diam-diam tanpa MDM).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    is AppUpdateUiState.Downloading -> {
                        val fraction = updateState.progressFraction
                        val downloadedLabel = AttachmentFormatters.formatBytes(updateState.downloadedBytes)
                        val totalLabel = updateState.totalBytes?.let { AttachmentFormatters.formatBytes(it) }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_download_progress_box"),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Mengunduh v${updateState.remote.versionName}...",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (totalLabel != null) "$downloadedLabel / $totalLabel" else downloadedLabel,
                                    style = MonoTextStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (fraction != null) {
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                )
                            }
                        }
                    }

                    is AppUpdateUiState.ReadyToInstall -> {
                        if (updateState.needsUnknownSourcesPermission) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = StatusPendingBg,
                                border = BorderStroke(1.dp, StatusPendingText.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_permission_required_card"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Security,
                                            contentDescription = null,
                                            tint = StatusPendingText,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "Izin Instal Aplikasi Diperlukan",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = StatusPendingText,
                                        )
                                    }
                                    Text(
                                        text = "APK sudah selesai diunduh. Aktifkan 'Izinkan dari sumber ini' di Pengaturan Android lalu installer sistem akan terbuka agar Anda dapat menekan Install / Update.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = StatusSyncedBg,
                                border = BorderStroke(1.dp, StatusSyncedText.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_ready_to_install_card"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.InstallMobile,
                                            contentDescription = null,
                                            tint = StatusSyncedText,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "Installer Sistem Dipicu",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = StatusSyncedText,
                                        )
                                    }
                                    Text(
                                        text = "Silakan tekan Install / Update pada jendela installer Android. Jika jendela tertutup, ketuk Buka Installer lagi.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    is AppUpdateUiState.Error -> {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = StatusErrorBg,
                            border = BorderStroke(1.dp, StatusErrorText.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_error_card"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = StatusErrorText,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = updateState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusErrorText,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (updateState) {
                is AppUpdateUiState.UpdateAvailable -> {
                    Button(
                        onClick = {
                            if (supportsInAppApkInstall) {
                                onDownloadAndInstall(updateState.remote)
                            } else {
                                onOpenExternalRelease(updateState.remote)
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("download_install_apk_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (supportsInAppApkInstall) "Unduh & Update" else "Buka Rilis")
                    }
                }

                is AppUpdateUiState.ReadyToInstall -> {
                    if (updateState.needsUnknownSourcesPermission) {
                        Button(
                            onClick = onOpenPermissionSettings,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("open_install_permission_button"),
                        ) {
                            Text("Buka Izin Pasang")
                        }
                    } else {
                        Button(
                            onClick = { onTriggerInstaller(updateState.remote, updateState.apkFilePath) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("trigger_system_installer_button"),
                        ) {
                            Text("Buka Installer")
                        }
                    }
                }

                is AppUpdateUiState.Error -> {
                    val retryRemote = updateState.retryRemote
                    Button(
                        onClick = {
                            if (retryRemote != null && supportsInAppApkInstall) {
                                onDownloadAndInstall(retryRemote)
                            } else {
                                onCheckUpdate(manifestUrlInput)
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("check_update_button"),
                    ) {
                        Text(if (retryRemote != null) "Coba Unduh Lagi" else "Cek Pembaruan")
                    }
                }

                else -> {
                    Button(
                        onClick = { onCheckUpdate(manifestUrlInput) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("check_update_button"),
                    ) {
                        Text("Cek Pembaruan")
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (updateState is AppUpdateUiState.ReadyToInstall && updateState.needsUnknownSourcesPermission) {
                    TextButton(
                        onClick = { onTriggerInstaller(updateState.remote, updateState.apkFilePath) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("trigger_system_installer_button"),
                    ) {
                        Text("Lanjut Pasang")
                    }
                }
                if (updateState is AppUpdateUiState.UpdateAvailable ||
                    updateState is AppUpdateUiState.UpToDate
                ) {
                    OutlinedButton(
                        onClick = { onCheckUpdate(manifestUrlInput) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Cek Ulang")
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Tutup")
                }
            }
        },
    )
}
