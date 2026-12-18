@file:Suppress("DEPRECATION")

package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.data.model.SignerNameAggregator
import com.example.data.model.WorkPermitFormOptions
import com.example.data.remote.AppsScriptTemplate
import com.example.data.remote.ChartCategoryCount
import com.example.data.remote.SheetStatsResponse
import com.example.platform.PlatformBackHandler
import com.example.platform.formatPercentId
import com.example.shared.generated.resources.Res
import com.example.shared.generated.resources.diagram_copy_chart
import com.example.shared.generated.resources.diagram_refresh
import com.example.ui.theme.ChartBlue
import com.example.ui.theme.ChartCrimson
import com.example.ui.theme.ChartGreen
import com.example.ui.theme.ChartIndigo
import com.example.ui.theme.ChartLime
import com.example.ui.theme.ChartOrange
import com.example.ui.theme.ChartPink
import com.example.ui.theme.ChartPurple
import com.example.ui.theme.ChartRed
import com.example.ui.theme.ChartTeal
import com.example.ui.theme.StatusSyncedBg
import com.example.ui.theme.StatusSyncedText
import com.example.ui.viewmodel.DiagramUiState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import org.jetbrains.compose.resources.stringResource

private val GoogleFormsChartPalette = listOf(
    ChartBlue,
    ChartRed,
    ChartOrange,
    ChartGreen,
    ChartPurple,
    ChartTeal,
    ChartPink,
    ChartLime,
    ChartCrimson,
    ChartIndigo,
)

private data class PieSliceItem(
    val label: String,
    val count: Int,
    val percentage: Float,
    val color: Color,
    val mergedVariants: List<ChartCategoryCount> = emptyList(),
)

@Composable
fun DiagramScreen(
    diagramState: DiagramUiState,
    isOnline: Boolean,
    onRefresh: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onBackToForm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlatformBackHandler(onBack = onBackToForm)

    val clipboardManager = LocalClipboardManager.current
    val successStats = (diagramState as? DiagramUiState.Success)?.stats
    val totalResponses = successStats?.totalResponses ?: 0
    val departmentSlices = remember(successStats) {
        successStats?.let {
            buildOrderedSlices(
                counts = it.departemenCounts.orEmpty(),
                preferredOrder = WorkPermitFormOptions.departments,
            )
        }.orEmpty()
    }
    val signerSlices = remember(successStats) {
        successStats?.namaPenandatanganCounts?.let {
            buildSignerSlices(counts = it, totalResponses = totalResponses)
        }
    }
    val permitTypeSlices = remember(successStats) {
        successStats?.let {
            buildOrderedSlices(
                counts = it.jenisIzinCounts.orEmpty(),
                preferredOrder = WorkPermitFormOptions.permitTypes,
            )
        }.orEmpty()
    }
    val workLevelSlices = remember(successStats) {
        successStats?.let {
            buildOrderedSlices(
                counts = it.tingkatPekerjaanCounts.orEmpty(),
                preferredOrder = WorkPermitFormOptions.workLevels,
            )
        }.orEmpty()
    }
    val locationSlices = remember(successStats) {
        successStats?.lokasiPekerjaanCounts?.let {
            buildSignerSlices(counts = it, totalResponses = totalResponses)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .testTag("diagram_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "drive_source_header") {
                DriveDataSourceCard(
                    diagramState = diagramState,
                    isOnline = isOnline,
                    onRefresh = onRefresh,
                )
            }

            when (diagramState) {
                is DiagramUiState.Idle,
                is DiagramUiState.Loading -> {
                    item(key = "diagram_loading") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("diagram_loading_card"),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Mengambil data diagram dari Google Drive...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                is DiagramUiState.ScriptUpdateRequired -> {
                    item(key = "diagram_script_update") {
                        ScriptUpdateGuideCard(
                            message = diagramState.message,
                            onCopyScript = {
                                clipboardManager.setText(AnnotatedString(diagramState.scriptCode))
                                onCopyText(
                                    diagramState.scriptCode,
                                    "Kode Google Apps Script terbaru (doGet + doPost) disalin.",
                                )
                            },
                            onRetry = onRefresh,
                        )
                    }
                }

                is DiagramUiState.Error -> {
                    item(key = "diagram_error") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("diagram_error_card"),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = if (diagramState.isOffline) Icons.Filled.CloudOff else Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = diagramState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Button(
                                    onClick = onRefresh,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("diagram_retry_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(Res.string.diagram_refresh))
                                }
                            }
                        }
                    }
                }

                is DiagramUiState.Success -> {
                    val stats: SheetStatsResponse = diagramState.stats
                    val total = stats.totalResponses ?: 0

                    if (total == 0) {
                        item(key = "diagram_empty") {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("diagram_empty_card"),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PieChart,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp),
                                    )
                                    Text(
                                        text = "Belum ada data jawaban di Google Sheet",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Data yang dikirim melalui tab FORM akan otomatis muncul di diagram ini.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "chart_departemen") {
                            GoogleFormsPieChartCard(
                                title = "Departemen",
                                subtitle = "所属部门",
                                totalResponses = total,
                                slices = departmentSlices,
                                cardTestTag = "chart_card_departemen",
                                onCopyChart = { summary ->
                                    clipboardManager.setText(AnnotatedString(summary))
                                    onCopyText(summary, "Ringkasan diagram Departemen disalin.")
                                },
                            )
                        }

                        if (!signerSlices.isNullOrEmpty()) {
                            item(key = "chart_nama_penandatangan") {
                                GoogleFormsPieChartCard(
                                    title = "Nama Penandatangan",
                                    subtitle = "签署人姓名",
                                    totalResponses = total,
                                    slices = signerSlices,
                                    cardTestTag = "chart_card_nama_penandatangan",
                                    initialVisibleLegendCount = 5,
                                    onCopyChart = { summary ->
                                        clipboardManager.setText(AnnotatedString(summary))
                                        onCopyText(summary, "Ringkasan diagram Nama Penandatangan disalin.")
                                    },
                                )
                            }
                        }

                        if (permitTypeSlices.isNotEmpty()) {
                            item(key = "chart_jenis_izin") {
                                GoogleFormsPieChartCard(
                                    title = "Jenis Izin Kerja",
                                    subtitle = "作业许可证类型",
                                    totalResponses = total,
                                    slices = permitTypeSlices,
                                    cardTestTag = "chart_card_jenis_izin",
                                    onCopyChart = { summary ->
                                        clipboardManager.setText(AnnotatedString(summary))
                                        onCopyText(summary, "Ringkasan diagram Jenis Izin Kerja disalin.")
                                    },
                                )
                            }
                        }

                        if (workLevelSlices.isNotEmpty()) {
                            item(key = "chart_tingkat") {
                                GoogleFormsPieChartCard(
                                    title = "Tingkat Pekerjaan",
                                    subtitle = "作业等级",
                                    totalResponses = total,
                                    slices = workLevelSlices,
                                    cardTestTag = "chart_card_tingkat",
                                    onCopyChart = { summary ->
                                        clipboardManager.setText(AnnotatedString(summary))
                                        onCopyText(summary, "Ringkasan diagram Tingkat Pekerjaan disalin.")
                                    },
                                )
                            }
                        }

                        if (!locationSlices.isNullOrEmpty()) {
                            item(key = "chart_lokasi_pekerjaan") {
                                GoogleFormsPieChartCard(
                                    title = "Lokasi Pekerjaan",
                                    subtitle = "作业地点",
                                    totalResponses = total,
                                    slices = locationSlices,
                                    cardTestTag = "chart_card_lokasi_pekerjaan",
                                    initialVisibleLegendCount = 5,
                                    onCopyChart = { summary ->
                                        clipboardManager.setText(AnnotatedString(summary))
                                        onCopyText(summary, "Ringkasan diagram Lokasi Pekerjaan disalin.")
                                    },
                                )
                            }
                        }

                        if (signerSlices == null || locationSlices == null) {
                            val missingTitle = when {
                                signerSlices == null && locationSlices == null ->
                                    "Aktifkan Diagram Penandatangan & Lokasi Pekerjaan"
                                signerSlices == null ->
                                    "Aktifkan Diagram Nama Penandatangan"
                                else ->
                                    "Aktifkan Diagram Lokasi Pekerjaan"
                            }
                            item(key = "chart_extra_columns_update") {
                                ScriptUpdateGuideCard(
                                    title = missingTitle,
                                    message = "Google Apps Script Anda belum mengembalikan data kolom Nama Penandatangan (C) dan Lokasi Pekerjaan (F). Salin kode terbaru lalu Deploy versi baru di Apps Script.",
                                    cardTestTag = "diagram_signer_script_update_card",
                                    copyButtonTestTag = "copy_signer_apps_script_button",
                                    retryButtonTestTag = "diagram_signer_script_retry_button",
                                    onCopyScript = {
                                        clipboardManager.setText(AnnotatedString(AppsScriptTemplate.CODE_GS))
                                        onCopyText(
                                            AppsScriptTemplate.CODE_GS,
                                            "Kode Google Apps Script terbaru (doGet + doPost) disalin.",
                                        )
                                    },
                                    onRetry = onRefresh,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DriveDataSourceCard(
    diagramState: DiagramUiState,
    isOnline: Boolean,
    onRefresh: () -> Unit,
) {
    val sheetLabel = when (diagramState) {
        is DiagramUiState.Success -> diagramState.stats.sheetName ?: "Form Responses 1"
        else -> "Form Responses 1"
    }
    val updatedText = when (diagramState) {
        is DiagramUiState.Success -> diagramState.stats.updatedAt?.let { "Diperbarui $it" } ?: "Tersinkron dengan Google Drive"
        is DiagramUiState.Loading -> "Memuat data dari Google Drive..."
        is DiagramUiState.ScriptUpdateRequired -> "Perlu pembaruan doGet di Apps Script"
        is DiagramUiState.Error -> if (isOnline) "Gagal memuat data Drive" else "Perangkat offline"
        is DiagramUiState.Idle -> "Menghubungkan ke Google Drive..."
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = StatusSyncedBg,
                    border = BorderStroke(1.dp, StatusSyncedText.copy(alpha = 0.2f)),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = StatusSyncedText,
                        modifier = Modifier
                            .padding(9.dp)
                            .size(18.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Diagram Google Drive ($sheetLabel)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = updatedText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            OutlinedButton(
                onClick = onRefresh,
                enabled = diagramState !is DiagramUiState.Loading,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("diagram_refresh_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(Res.string.diagram_refresh),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(Res.string.diagram_refresh),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun GoogleFormsPieChartCard(
    title: String,
    subtitle: String,
    totalResponses: Int,
    slices: List<PieSliceItem>,
    cardTestTag: String,
    onCopyChart: (String) -> Unit,
    initialVisibleLegendCount: Int? = null,
) {
    var selectedLabel by remember(slices) { mutableStateOf<String?>(null) }
    var isLegendExpanded by remember(slices) { mutableStateOf(false) }
    val limit = initialVisibleLegendCount
    val hasExpandableLegend = limit != null && slices.size > limit
    val visibleLegendSlices = if (limit != null && slices.size > limit && !isLegendExpanded) {
        slices.take(limit)
    } else {
        slices
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTestTag),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text(
                                text = "$totalResponses jawaban",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                TextButton(
                    onClick = {
                        val summary = buildString {
                            appendLine("$title ($subtitle) — $totalResponses jawaban")
                            slices.filter { it.count > 0 }.forEach { slice ->
                                appendLine("• ${slice.label}: ${slice.count} (${formatPercentId(slice.percentage)})")
                            }
                        }.trim()
                        onCopyChart(summary)
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${cardTestTag}_copy"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(Res.string.diagram_copy_chart),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.diagram_copy_chart),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val sideBySide = maxWidth >= 280.dp && !isLegendExpanded
                if (sideBySide) {
                    val pieSize = when {
                        maxWidth >= 460.dp -> 184.dp
                        maxWidth >= 320.dp -> 148.dp
                        else -> 132.dp
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        PieChartCanvas(
                            slices = slices,
                            selectedLabel = selectedLabel,
                            modifier = Modifier
                                .size(pieSize)
                                .testTag("${cardTestTag}_canvas"),
                        )
                        PieChartLegend(
                            slices = visibleLegendSlices,
                            selectedLabel = selectedLabel,
                            onSelectSlice = { label ->
                                selectedLabel = if (selectedLabel == label) null else label
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        PieChartCanvas(
                            slices = slices,
                            selectedLabel = selectedLabel,
                            modifier = Modifier
                                .size(176.dp)
                                .testTag("${cardTestTag}_canvas"),
                        )
                        PieChartLegend(
                            slices = visibleLegendSlices,
                            selectedLabel = selectedLabel,
                            onSelectSlice = { label ->
                                selectedLabel = if (selectedLabel == label) null else label
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (hasExpandableLegend) {
                OutlinedButton(
                    onClick = { isLegendExpanded = !isLegendExpanded },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("${cardTestTag}_toggle_expand"),
                ) {
                    Icon(
                        imageVector = if (isLegendExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isLegendExpanded) {
                            "Ringkas daftar"
                        } else {
                            "Tampilkan semua (${slices.size})"
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            val activeSlice = slices.firstOrNull { it.label == selectedLabel }
            AnimatedVisibility(visible = activeSlice != null) {
                activeSlice?.let { slice ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(slice.color),
                                )
                                Text(
                                    text = slice.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                text = "${slice.count} jawaban (${formatPercentId(slice.percentage)})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (slice.mergedVariants.size > 1) {
                            val variantText = slice.mergedVariants.joinToString(", ") { "${it.label} (${it.count})" }
                            Text(
                                text = "Digabung dari penulisan serupa: $variantText",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PieChartCanvas(
    slices: List<PieSliceItem>,
    selectedLabel: String?,
    modifier: Modifier = Modifier,
) {
    val nonZeroSlices = remember(slices) { slices.filter { it.count > 0 } }
    val textMeasurer = rememberTextMeasurer()
    val separatorColor = MaterialTheme.colorScheme.surface
    val percentageLabelStyle = remember {
        TextStyle(
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }

    Canvas(modifier = modifier) {
        val diameter = min(size.width, size.height)
        val radius = diameter / 2f
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)
        val totalCount = nonZeroSlices.sumOf { it.count }.coerceAtLeast(1)

        var startAngle = -90f
        nonZeroSlices.forEach { slice ->
            val sweepAngle = (slice.count.toFloat() / totalCount.toFloat()) * 360f
            val isHighlighted = selectedLabel == null || selectedLabel == slice.label
            val sliceColor = if (isHighlighted) slice.color else slice.color.copy(alpha = 0.45f)

            drawArc(
                color = sliceColor,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = true,
                topLeft = topLeft,
                size = arcSize,
            )

            if (nonZeroSlices.size > 1) {
                drawArc(
                    color = separatorColor,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = true,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 1.8.dp.toPx()),
                )
            }

            if (slice.percentage >= 4.5f) {
                val midAngleRad = (startAngle + sweepAngle / 2f) * (PI / 180.0)
                val labelRadius = radius * 0.62f
                val cx = topLeft.x + radius + (labelRadius * cos(midAngleRad)).toFloat()
                val cy = topLeft.y + radius + (labelRadius * sin(midAngleRad)).toFloat()
                val layoutResult = textMeasurer.measure(
                    text = formatPercentId(slice.percentage),
                    style = percentageLabelStyle,
                )

                drawText(
                    textLayoutResult = layoutResult,
                    topLeft = Offset(
                        x = cx - (layoutResult.size.width / 2f),
                        y = cy - (layoutResult.size.height / 2f),
                    ),
                )
            }

            startAngle += sweepAngle
        }
    }
}

@Composable
private fun PieChartLegend(
    slices: List<PieSliceItem>,
    selectedLabel: String?,
    onSelectSlice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        slices.forEach { slice ->
            val isSelected = selectedLabel == slice.label
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) slice.color.copy(alpha = 0.08f) else Color.Transparent)
                    .clickable { onSelectSlice(slice.label) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(slice.color),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (slice.mergedVariants.size > 1) {
                        Text(
                            text = "Gabungan ${slice.mergedVariants.size} penulisan serupa",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (slice.count > 0) {
                    Text(
                        text = formatPercentId(slice.percentage),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScriptUpdateGuideCard(
    message: String,
    onCopyScript: () -> Unit,
    onRetry: () -> Unit,
    title: String = "Aktifkan Pembacaan Diagram di Apps Script",
    cardTestTag: String = "diagram_script_update_card",
    copyButtonTestTag: String = "copy_apps_script_button",
    retryButtonTestTag: String = "diagram_script_retry_button",
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTestTag),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Salin kode Apps Script terbaru (sudah dilengkapi fungsi doGet untuk membaca Google Sheet & doPost untuk simpan data), tempel di Apps Script Anda, lalu Deploy versi baru.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onCopyScript,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(copyButtonTestTag),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Salin Kode Script")
                }
                OutlinedButton(
                    onClick = onRetry,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(retryButtonTestTag),
                ) {
                    Text("Cek Ulang")
                }
            }
        }
    }
}

private fun buildSignerSlices(
    counts: List<ChartCategoryCount>,
    totalResponses: Int,
): List<PieSliceItem> {
    return SignerNameAggregator.aggregate(
        counts = counts,
        totalResponses = totalResponses,
    ).mapIndexed { idx, item ->
        PieSliceItem(
            label = item.label,
            count = item.count,
            percentage = item.percentage,
            color = GoogleFormsChartPalette[idx % GoogleFormsChartPalette.size],
            mergedVariants = item.mergedVariants,
        )
    }
}

private fun buildOrderedSlices(
    counts: List<ChartCategoryCount>,
    preferredOrder: List<String>,
): List<PieSliceItem> {
    val countByLabel = counts.associate { it.label.trim() to it.count.coerceAtLeast(0) }
    val orderedLabels = buildList {
        preferredOrder.forEach { add(it) }
        counts.map { it.label.trim() }
            .filter { it.isNotBlank() && it !in preferredOrder }
            .forEach { add(it) }
    }
    val total = counts.sumOf { it.count.coerceAtLeast(0) }.coerceAtLeast(1)

    return orderedLabels.mapIndexed { idx, label ->
        val count = countByLabel[label] ?: 0
        PieSliceItem(
            label = label,
            count = count,
            percentage = (count.toFloat() / total.toFloat()) * 100f,
            color = GoogleFormsChartPalette[idx % GoogleFormsChartPalette.size],
        )
    }
}
