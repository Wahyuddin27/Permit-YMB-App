package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.data.local.PickedMediaFile
import com.example.data.model.LocalAttachment
import com.example.data.model.SheetSyncConfig
import com.example.data.model.SyncStatus
import com.example.data.model.WorkPermitFormOptions
import com.example.data.model.WorkPermitFormState
import com.example.data.model.WorkPermitSubmission
import com.example.data.model.WorkPermitValidator
import com.example.platform.rememberLocationPhotoLauncher
import com.example.platform.rememberPermitDocsLauncher
import com.example.platform.rememberPermitImagesLauncher
import com.example.ui.components.AttachmentItemCard
import com.example.ui.components.NativeDatePickerCard
import com.example.ui.components.NativeRadioTile
import com.example.ui.components.NativeSectionContainer
import com.example.ui.components.PermitAppHeaderBanner
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.StatusSyncedText
import kotlinx.coroutines.launch

private enum class DatePickerTarget {
    START_DATE,
    END_DATE,
}

private enum class UploadSheetTarget {
    PERMIT_DOCS,
    LOCATION_PHOTO,
}

private const val FIRST_SECTION_LIST_INDEX = 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermitFormScreen(
    formState: WorkPermitFormState,
    sheetConfig: SheetSyncConfig,
    isOnline: Boolean,
    lastSubmittedRecord: WorkPermitSubmission?,
    todayUtcMillis: () -> Long,
    onOpenCamera: (CameraCaptureTarget) -> Unit,
    onSelectDepartment: (String) -> Unit,
    onUpdateSignerName: (String) -> Unit,
    onSelectPermitType: (String) -> Unit,
    onUpdatePermitTypeOther: (String) -> Unit,
    onSelectWorkLevel: (String) -> Unit,
    onUpdateWorkLocation: (String) -> Unit,
    onUpdateWorkDescription: (String) -> Unit,
    onSelectStartDate: (Long) -> Unit,
    onSelectEndDate: (Long) -> Unit,
    onAddPermitDocuments: (List<PickedMediaFile>) -> Unit,
    onRemovePermitDocument: (LocalAttachment) -> Unit,
    onSetLocationPhoto: (PickedMediaFile?) -> Unit,
    onRemoveLocationPhoto: () -> Unit,
    onUpdateRemarks: (String) -> Unit,
    onSubmit: ((Int) -> Unit) -> Unit,
    onClearForm: () -> Unit,
    onDismissSubmittedDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var activeDatePicker by remember { mutableStateOf<DatePickerTarget?>(null) }
    var activeUploadSheet by remember { mutableStateOf<UploadSheetTarget?>(null) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val launchPermitDocs = rememberPermitDocsLauncher(onPicked = onAddPermitDocuments)
    val launchPermitImages = rememberPermitImagesLauncher(
        maxItems = WorkPermitFormOptions.MAX_PERMIT_DOCS,
        onPicked = onAddPermitDocuments,
    )
    val launchLocationPhoto = rememberLocationPhotoLauncher(onPicked = onSetLocationPhoto)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .testTag("permit_form_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "app_header") {
                PermitAppHeaderBanner(
                    sheetConnected = sheetConfig.appsScriptUrl.isNotBlank(),
                    isOnline = isOnline,
                    draftSaved = formState.draftSavedAtMillis != null,
                    hasAnyInput = formState.hasAnyInput,
                    onRequestReset = { showClearConfirmDialog = true },
                )
            }

            item(key = "completion_bar") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (formState.isAllRequiredValid) {
                                    "Semua kolom wajib (*) lengkap"
                                } else {
                                    "Isi seluruh kolom bertanda (*) lalu kirim"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (formState.isAllRequiredValid) {
                                    StatusSyncedText
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                text = "${formState.completedRequiredCount}/${formState.totalRequiredCount} terisi",
                                style = MonoTextStyle,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        LinearProgressIndicator(
                            progress = {
                                formState.completedRequiredCount.toFloat() /
                                    formState.totalRequiredCount.toFloat()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = if (formState.isAllRequiredValid) {
                                StatusSyncedText
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                }
            }

            item(key = "section_department") {
                NativeSectionContainer(
                    title = "Pilih Departemen",
                    subtitleZh = "所属部门",
                    errorText = formState.errors.departmentError,
                ) {
                    val pairs = WorkPermitFormOptions.departments.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pairs.forEachIndexed { rowIdx, rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEachIndexed { colIdx, dept ->
                                    val index = rowIdx * 2 + colIdx
                                    NativeRadioTile(
                                        label = dept,
                                        selected = formState.department == dept,
                                        onSelect = { onSelectDepartment(dept) },
                                        testTag = "department_radio_$index",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            item(key = "section_signer") {
                NativeSectionContainer(
                    title = "Nama Penandatangan",
                    subtitleZh = "签署人姓名",
                    hasError = formState.errors.signerNameError != null,
                ) {
                    OutlinedTextField(
                        value = formState.signerName,
                        onValueChange = onUpdateSignerName,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("signer_name_input"),
                        label = { Text("Nama lengkap penanggung jawab / penandatangan *") },
                        leadingIcon = {
                            Icon(Icons.Filled.Person, contentDescription = null)
                        },
                        singleLine = true,
                        isError = formState.errors.signerNameError != null,
                        supportingText = formState.errors.signerNameError?.let { msg ->
                            { Text(msg) }
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next,
                        ),
                        shape = MaterialTheme.shapes.small,
                    )
                }
            }

            item(key = "section_permit_type") {
                NativeSectionContainer(
                    title = "Jenis Izin Kerja",
                    subtitleZh = "作业许可证类型",
                    errorText = formState.errors.permitTypeError ?: formState.errors.permitTypeOtherError,
                ) {
                    val pairs = WorkPermitFormOptions.permitTypes.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pairs.forEachIndexed { rowIdx, rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEachIndexed { colIdx, type ->
                                    val index = rowIdx * 2 + colIdx
                                    NativeRadioTile(
                                        label = type,
                                        selected = formState.permitType == type,
                                        onSelect = { onSelectPermitType(type) },
                                        testTag = "permit_type_radio_$index",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }

                        val isOtherSelected = formState.permitType == WorkPermitFormOptions.PERMIT_TYPE_OTHER
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable(role = Role.RadioButton) {
                                    onSelectPermitType(WorkPermitFormOptions.PERMIT_TYPE_OTHER)
                                }
                                .testTag("permit_type_radio_other"),
                            shape = MaterialTheme.shapes.small,
                            color = if (isOtherSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                            },
                            border = BorderStroke(
                                width = if (isOtherSelected) 1.5.dp else 1.dp,
                                color = if (isOtherSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    RadioButton(
                                        selected = isOtherSelected,
                                        onClick = null,
                                    )
                                    Text(
                                        text = "Yang lain:",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isOtherSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                                AnimatedVisibility(visible = isOtherSelected) {
                                    OutlinedTextField(
                                        value = formState.permitTypeOther,
                                        onValueChange = onUpdatePermitTypeOther,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("permit_type_other_input"),
                                        label = { Text("Tuliskan jenis izin kerja lainnya *") },
                                        singleLine = true,
                                        isError = formState.errors.permitTypeOtherError != null,
                                        supportingText = formState.errors.permitTypeOtherError?.let { msg ->
                                            { Text(msg) }
                                        },
                                        shape = MaterialTheme.shapes.small,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "section_work_level") {
                NativeSectionContainer(
                    title = "Tingkat Pekerjaan",
                    subtitleZh = "作业等级",
                    errorText = formState.errors.workLevelError,
                ) {
                    val levelPairs = WorkPermitFormOptions.workLevels.chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        levelPairs.forEachIndexed { rowIdx, rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEachIndexed { colIdx, level ->
                                    val index = rowIdx * 2 + colIdx
                                    val dotColor = when (level) {
                                        "Tingkat 1" -> Color(0xFFDC2626)
                                        "Tingkat 2" -> Color(0xFFD97706)
                                        "Tingkat 3" -> Color(0xFF2563EB)
                                        "Tingkat Khusus" -> Color(0xFF7C3AED)
                                        else -> Color(0xFF146C43)
                                    }
                                    NativeRadioTile(
                                        label = level,
                                        selected = formState.workLevel == level,
                                        onSelect = { onSelectWorkLevel(level) },
                                        testTag = "work_level_radio_$index",
                                        accentDotColor = dotColor,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            item(key = "section_location_desc") {
                NativeSectionContainer(
                    title = "Detail Lokasi & Uraian Pekerjaan",
                    subtitleZh = "作业地点 & 作业内容",
                    hasError = formState.errors.workLocationError != null || formState.errors.workDescriptionError != null,
                ) {
                    OutlinedTextField(
                        value = formState.workLocation,
                        onValueChange = onUpdateWorkLocation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("work_location_input"),
                        label = { Text("Lokasi Pekerjaan *") },
                        leadingIcon = {
                            Icon(Icons.Filled.LocationOn, contentDescription = null)
                        },
                        singleLine = true,
                        isError = formState.errors.workLocationError != null,
                        supportingText = formState.errors.workLocationError?.let { msg ->
                            { Text(msg) }
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next,
                        ),
                        shape = MaterialTheme.shapes.small,
                    )

                    OutlinedTextField(
                        value = formState.workDescription,
                        onValueChange = onUpdateWorkDescription,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("work_description_input"),
                        label = { Text("Uraian Pekerjaan *") },
                        minLines = 3,
                        maxLines = 5,
                        isError = formState.errors.workDescriptionError != null,
                        supportingText = formState.errors.workDescriptionError?.let { msg ->
                            { Text(msg) }
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                        ),
                        shape = MaterialTheme.shapes.small,
                    )
                }
            }

            item(key = "section_schedule") {
                NativeSectionContainer(
                    title = "Jadwal Pelaksanaan Kerja",
                    subtitleZh = "开始 / 完成时间",
                    errorText = when {
                        formState.errors.startDateError != null && formState.errors.endDateError != null ->
                            "Waktu mulai & berakhir bekerja wajib dipilih"
                        else -> formState.errors.startDateError ?: formState.errors.endDateError
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NativeDatePickerCard(
                            label = "Mulai Bekerja *",
                            formattedDate = formState.startDateFormatted,
                            onClick = { activeDatePicker = DatePickerTarget.START_DATE },
                            isError = formState.errors.startDateError != null,
                            testTag = "start_date_picker",
                            modifier = Modifier.weight(1f),
                        )
                        NativeDatePickerCard(
                            label = "Berakhir Bekerja *",
                            formattedDate = formState.endDateFormatted,
                            onClick = { activeDatePicker = DatePickerTarget.END_DATE },
                            isError = formState.errors.endDateError != null,
                            testTag = "end_date_picker",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = {
                                val today = todayUtcMillis()
                                if (formState.startDateMillis == null) onSelectStartDate(today)
                                if (formState.endDateMillis == null) onSelectEndDate(today)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Gunakan Tanggal Hari Ini")
                        }
                    }
                }
            }

            item(key = "section_permit_docs") {
                NativeSectionContainer(
                    title = "Dokumentasi Izin Kerja",
                    subtitleZh = "许可文件",
                    helperText = "Foto izin kerja (Fisik/Portal K3). Maks 5 file (PDF, dokumen, drawing, atau image; maks 10 MB/file).",
                    errorText = formState.errors.permitDocsError,
                ) {
                    val canAddMore = formState.permitDocuments.size < WorkPermitFormOptions.MAX_PERMIT_DOCS
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onOpenCamera(CameraCaptureTarget.PERMIT_DOCUMENT) },
                            enabled = canAddMore,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("camera_permit_docs_button"),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text("Kamera")
                        }

                        OutlinedButton(
                            onClick = { activeUploadSheet = UploadSheetTarget.PERMIT_DOCS },
                            enabled = canAddMore,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("add_permit_docs_button"),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text("File / Galeri")
                        }
                    }

                    Text(
                        text = "${formState.permitDocuments.size} / ${WorkPermitFormOptions.MAX_PERMIT_DOCS} file terlampir",
                        style = MonoTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (formState.permitDocuments.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            formState.permitDocuments.forEach { doc ->
                                AttachmentItemCard(
                                    attachment = doc,
                                    onRemove = { onRemovePermitDocument(doc) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "section_location_photo") {
                NativeSectionContainer(
                    title = "Foto Lokasi Izin Kerja",
                    subtitleZh = "Foto lokasi",
                    helperText = "Ambil 1 foto lokasi kerja via kamera atau galeri (Maks 10 MB).",
                    errorText = formState.errors.locationPhotoError,
                ) {
                    val photo = formState.locationPhoto
                    if (photo != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AsyncImage(
                                model = photo.localFilePath,
                                contentDescription = "Pratinjau foto lokasi",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(MaterialTheme.shapes.small),
                            )
                            AttachmentItemCard(
                                attachment = photo,
                                onRemove = onRemoveLocationPhoto,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onOpenCamera(CameraCaptureTarget.LOCATION_PHOTO) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("camera_location_photo_button"),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(if (photo == null) "Kamera" else "Foto Ulang")
                        }

                        OutlinedButton(
                            onClick = { launchLocationPhoto() },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_location_photo_button"),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text("Galeri")
                        }
                    }
                }
            }

            item(key = "section_remarks") {
                NativeSectionContainer(
                    title = "Keterangan Tambahan (Opsional)",
                    subtitleZh = "备注",
                    isRequired = false,
                ) {
                    OutlinedTextField(
                        value = formState.remarks,
                        onValueChange = onUpdateRemarks,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remarks_input"),
                        label = { Text("Catatan atau keterangan tambahan") },
                        minLines = 2,
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                        ),
                        shape = MaterialTheme.shapes.small,
                    )
                }
            }

            item(key = "section_submit") {
                val missingFields = remember(formState) {
                    WorkPermitValidator.missingFieldLabels(formState)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pre_submit_summary_card"),
                        shape = MaterialTheme.shapes.medium,
                        color = if (missingFields.isEmpty()) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (missingFields.isEmpty()) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Status Kelengkapan",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (missingFields.isEmpty()) {
                                        "Siap Kirim"
                                    } else {
                                        "${missingFields.size} wajib belum lengkap"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (missingFields.isEmpty()) {
                                        StatusSyncedText
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                )
                            }
                            if (missingFields.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    text = "Wajib dilengkapi: ${missingFields.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onSubmit { firstErrorOffset ->
                                coroutineScope.launch {
                                    listState.animateScrollToItem(
                                        FIRST_SECTION_LIST_INDEX + firstErrorOffset
                                    )
                                }
                            }
                        },
                        enabled = !formState.isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("submit_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        if (formState.isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.size(8.dp))
                            Text("Menyimpan...")
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = if (!isOnline) "Simpan Antrean" else "Kirim Izin Kerja",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }

    activeUploadSheet?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { activeUploadSheet = null },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    text = if (target == UploadSheetTarget.PERMIT_DOCS) {
                        "Tambah Dokumentasi Izin Kerja"
                    } else {
                        "Pilih Foto Lokasi Izin Kerja"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
                Text(
                    text = "File disimpan lokal di perangkat (tidak masuk Google Drive responden).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                )

                ListItem(
                    headlineContent = { Text("Ambil Foto dengan Kamera") },
                    supportingContent = { Text("Foto langsung di lokasi kerja") },
                    leadingContent = {
                        Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    modifier = Modifier
                        .clickable {
                            activeUploadSheet = null
                            onOpenCamera(
                                if (target == UploadSheetTarget.PERMIT_DOCS) {
                                    CameraCaptureTarget.PERMIT_DOCUMENT
                                } else {
                                    CameraCaptureTarget.LOCATION_PHOTO
                                }
                            )
                        }
                        .testTag("upload_option_camera"),
                )

                ListItem(
                    headlineContent = { Text("Pilih Foto dari Galeri") },
                    supportingContent = { Text("JPG, PNG, WEBP (Maks 10 MB)") },
                    leadingContent = {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    modifier = Modifier
                        .clickable {
                            activeUploadSheet = null
                            if (target == UploadSheetTarget.PERMIT_DOCS) {
                                launchPermitImages()
                            } else {
                                launchLocationPhoto()
                            }
                        }
                        .testTag("upload_option_gallery"),
                )

                if (target == UploadSheetTarget.PERMIT_DOCS) {
                    ListItem(
                        headlineContent = { Text("Pilih PDF, Dokumen, atau Drawing") },
                        supportingContent = { Text("PDF, DOC/DOCX, XLS/XLSX, DWG, Gambar (Maks 5 file)") },
                        leadingContent = {
                            Icon(Icons.Filled.AttachFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        modifier = Modifier
                            .clickable {
                                activeUploadSheet = null
                                launchPermitDocs()
                            }
                            .testTag("upload_option_document"),
                    )
                }
            }
        }
    }

    activeDatePicker?.let { target ->
        val initialMillis = when (target) {
            DatePickerTarget.START_DATE -> formState.startDateMillis
            DatePickerTarget.END_DATE -> formState.endDateMillis ?: formState.startDateMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { activeDatePicker = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            when (target) {
                                DatePickerTarget.START_DATE -> onSelectStartDate(millis)
                                DatePickerTarget.END_DATE -> onSelectEndDate(millis)
                            }
                        }
                        activeDatePicker = null
                    }
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeDatePicker = null }) {
                    Text("Batal")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Reset formulir?") },
            text = { Text("Semua isian dan lampiran yang belum dikirim akan dihapus dari draf.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmDialog = false
                        coroutineScope.launch { listState.animateScrollToItem(0) }
                        onClearForm()
                    }
                ) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Batal")
                }
            },
        )
    }

    lastSubmittedRecord?.let { record ->
        val synced = record.syncStatus == SyncStatus.SYNCED.name
        val queued = record.syncStatus == SyncStatus.QUEUED.name
        val failed = record.syncStatus == SyncStatus.FAILED.name
        AlertDialog(
            onDismissRequest = {
                coroutineScope.launch { listState.animateScrollToItem(0) }
                onDismissSubmittedDialog()
            },
            icon = {
                Icon(
                    imageVector = when {
                        synced -> Icons.Filled.CloudDone
                        failed -> Icons.Filled.CloudOff
                        else -> Icons.Filled.CheckCircle
                    },
                    contentDescription = null,
                    tint = if (synced) StatusSyncedText else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp),
                )
            },
            title = {
                Text(
                    text = when {
                        synced -> "Terkirim ke Google Sheet"
                        queued -> "Masuk Antrean Lokal (Offline)"
                        failed -> "Tersimpan Lokal (Gagal Kirim)"
                        else -> "Data Tersimpan di Perangkat"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${record.department} • ${record.signerName}",
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when {
                            synced -> "Data & lampiran berhasil masuk ke Google Sheet tanpa login responden."
                            queued -> "Tidak ada koneksi internet atau kirim otomatis nonaktif. Data sudah aman di database lokal dan akan dikirim otomatis ke Google Sheet saat perangkat terhubung ke internet."
                            failed -> "Data tetap aman tersimpan di database lokal. Alasan gagal: ${record.syncMessage}"
                            else -> "Data izin kerja & lampiran sudah tersimpan aman di database lokal perangkat."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch { listState.animateScrollToItem(0) }
                        onDismissSubmittedDialog()
                    }
                ) {
                    Text("Isi Izin Baru")
                }
            },
        )
    }
}
