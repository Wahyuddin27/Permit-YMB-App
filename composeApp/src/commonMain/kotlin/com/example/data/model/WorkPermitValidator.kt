package com.example.data.model

object WorkPermitValidator {

    fun validateAll(state: WorkPermitFormState): FormFieldErrors {
        val start = state.startDateMillis
        val end = state.endDateMillis
        val endError = when {
            end == null -> "Waktu berakhir bekerja wajib dipilih"
            start != null && end < start -> "Tanggal berakhir tidak boleh sebelum tanggal mulai"
            else -> null
        }

        return FormFieldErrors(
            departmentError = if (state.department.isBlank()) "Pilih salah satu departemen" else null,
            signerNameError = if (state.signerName.trim().isBlank()) "Nama penandatangan wajib diisi" else null,
            permitTypeError = if (state.permitType.isBlank()) "Pilih salah satu jenis izin kerja" else null,
            permitTypeOtherError = if (
                state.permitType == WorkPermitFormOptions.PERMIT_TYPE_OTHER &&
                state.permitTypeOther.trim().isBlank()
            ) {
                "Tuliskan jenis izin kerja lainnya"
            } else {
                null
            },
            workLevelError = if (state.workLevel.isBlank()) "Pilih tingkat pekerjaan" else null,
            workLocationError = if (state.workLocation.trim().isBlank()) "Lokasi pekerjaan wajib diisi" else null,
            workDescriptionError = if (state.workDescription.trim().isBlank()) "Uraian pekerjaan wajib diisi" else null,
            startDateError = if (start == null) "Waktu mulai bekerja wajib dipilih" else null,
            endDateError = endError,
            permitDocsError = if (state.permitDocuments.isEmpty()) "Unggah minimal 1 file dokumentasi izin kerja" else null,
            locationPhotoError = if (state.locationPhoto == null) "Unggah 1 foto lokasi izin kerja" else null,
        )
    }

    /**
     * Returns the LazyColumn item index (offset from item 2) of the first section with a validation error.
     */
    fun firstErrorSectionOffset(errors: FormFieldErrors): Int? = when {
        errors.departmentError != null -> 0
        errors.signerNameError != null -> 1
        errors.permitTypeError != null || errors.permitTypeOtherError != null -> 2
        errors.workLevelError != null -> 3
        errors.workLocationError != null || errors.workDescriptionError != null -> 4
        errors.startDateError != null || errors.endDateError != null -> 5
        errors.permitDocsError != null -> 6
        errors.locationPhotoError != null -> 7
        else -> null
    }

    fun missingFieldLabels(state: WorkPermitFormState): List<String> {
        val errors = validateAll(state)
        return buildList {
            if (errors.departmentError != null) add("Departemen")
            if (errors.signerNameError != null) add("Nama Penandatangan")
            if (errors.permitTypeError != null) add("Jenis Izin Kerja")
            if (errors.permitTypeOtherError != null) add("Jenis Izin Lainnya")
            if (errors.workLevelError != null) add("Tingkat Pekerjaan")
            if (errors.workLocationError != null) add("Lokasi Pekerjaan")
            if (errors.workDescriptionError != null) add("Uraian Pekerjaan")
            if (errors.startDateError != null) add("Mulai Bekerja")
            if (errors.endDateError != null) add("Berakhir Bekerja")
            if (errors.permitDocsError != null) add("Dokumentasi Izin Kerja")
            if (errors.locationPhotoError != null) add("Foto Lokasi Izin Kerja")
        }
    }
}
