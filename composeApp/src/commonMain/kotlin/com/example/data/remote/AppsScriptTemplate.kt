package com.example.data.remote

object AppsScriptTemplate {
    const val CODE_GS = """const SHEET_NAME = "Form Responses 1";
const DRIVE_FOLDER_NAME = "Lampiran_Izin_Kerja";

function getTargetSheet_(ss) {
  return ss.getSheetByName(SHEET_NAME)
    || ss.getSheetByName("Form_Responses 1")
    || ss.getSheets()[0];
}

function findFirstEmptyRow_(sheet) {
  const lastRow = sheet.getLastRow();
  if (lastRow <= 1) return 2;
  const values = sheet.getRange(1, 1, lastRow, 7).getValues();
  for (let i = 1; i < values.length; i++) {
    const hasData = values[i].some(function(cell) {
      return cell !== null && cell !== undefined && cell.toString().trim() !== "";
    });
    if (!hasData) {
      return i + 1;
    }
  }
  return lastRow + 1;
}

function doGet(e) {
  const action = (e && e.parameter && e.parameter.action) ? e.parameter.action.toString() : "";
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const sheet = getTargetSheet_(ss);

  if (action === "stats") {
    if (!sheet || sheet.getLastRow() <= 1) {
      return jsonResponse_({
        status: "ok",
        sheetName: SHEET_NAME,
        totalResponses: 0,
        departemenCounts: [],
        namaPenandatanganCounts: [],
        jenisIzinCounts: [],
        tingkatPekerjaanCounts: [],
        lokasiPekerjaanCounts: [],
        updatedAt: Utilities.formatDate(new Date(), Session.getScriptTimeZone(), "dd/MM/yyyy HH:mm:ss"),
        message: "Belum ada data jawaban di Google Sheet."
      });
    }

    const lastRow = sheet.getLastRow();
    // Ambil kolom B (Departemen), C (Nama), D (Jenis Izin Kerja), E (Tingkat Pekerjaan), F (Lokasi Pekerjaan)
    const rows = sheet.getRange(2, 2, lastRow - 1, 5).getValues();
    const deptMap = {};
    const signerMap = {};
    const typeMap = {};
    const levelMap = {};
    const locationMap = {};
    let total = 0;

    rows.forEach(function(row) {
      const dept = (row[0] || "").toString().trim();
      const rawSigner = (row[1] || "").toString().trim();
      const type = (row[2] || "").toString().trim();
      const level = (row[3] || "").toString().trim();
      const rawLocation = (row[4] || "").toString().trim();
      if (!dept && !rawSigner && !type && !level && !rawLocation) return;
      total++;
      if (dept) deptMap[dept] = (deptMap[dept] || 0) + 1;
      const signer = (!rawSigner || rawSigner === "-") ? "Unknown" : rawSigner.replace(/\s+/g, " ");
      signerMap[signer] = (signerMap[signer] || 0) + 1;
      if (type) typeMap[type] = (typeMap[type] || 0) + 1;
      if (level) levelMap[level] = (levelMap[level] || 0) + 1;
      const location = (!rawLocation || rawLocation === "-") ? "Unknown" : rawLocation.replace(/\s+/g, " ");
      locationMap[location] = (locationMap[location] || 0) + 1;
    });

    return jsonResponse_({
      status: "ok",
      sheetName: sheet.getName(),
      totalResponses: total,
      departemenCounts: mapToSortedArray_(deptMap),
      namaPenandatanganCounts: mapToSortedArray_(signerMap),
      jenisIzinCounts: mapToSortedArray_(typeMap),
      tingkatPekerjaanCounts: mapToSortedArray_(levelMap),
      lokasiPekerjaanCounts: mapToSortedArray_(locationMap),
      updatedAt: Utilities.formatDate(new Date(), Session.getScriptTimeZone(), "dd/MM/yyyy HH:mm:ss"),
      message: "Data diagram berhasil dimuat dari Google Sheet."
    });
  }

  return jsonResponse_({
    status: "ok",
    sheetName: sheet ? sheet.getName() : SHEET_NAME,
    message: "Endpoint Google Sheet Izin Kerja aktif dan siap menerima data tanpa login responden."
  });
}

function doPost(e) {
  const lock = LockService.getScriptLock();
  lock.waitLock(30000);

  try {
    if (!e || !e.postData || !e.postData.contents) {
      throw new Error("Payload JSON kosong.");
    }

    const data = JSON.parse(e.postData.contents);
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    let sheet = getTargetSheet_(ss);

    if (!sheet) {
      sheet = ss.insertSheet(SHEET_NAME);
      sheet.appendRow([
        "Timestamp",
        "Departemen\n所属部门",
        "Nama Penandatangan\n签署人姓名",
        "Jenis Izin Kerja\n作业许可证类型",
        "Tingkat Pekerjaan\n作业等级",
        "Lokasi Pekerjaan\n作业地点",
        "Uraian Pekerjaan\n作业内容",
        "Waktu Mulai Bekerja\n作业开始时间",
        "Waktu Berakhir Bekerja\n任务完成时间",
        "Dokumentasi Izin Kerja\n许可文件",
        "Keterangan\n备注",
        "Email Address",
        "Foto Lokasi Izin Kerja"
      ]);
      sheet.getRange(1, 1, 1, 13).setFontWeight("bold");
    }

    const docLinks = [];
    let locationLink = "";
    const shouldUpload = data.uploadFilesToOwnerDrive !== false;

    if (shouldUpload) {
      const rootFolder = getOrCreateFolder_(DRIVE_FOLDER_NAME);
      const docFolder = getOrCreateSubFolder_(rootFolder, "Dokumentasi_Izin_Kerja");
      const locFolder = getOrCreateSubFolder_(rootFolder, "Foto_Lokasi_Izin_Kerja");

      const rawName = (data.namaPenandatangan || "Responden").toString().trim();
      const safeSigner = rawName.replace(/[^a-zA-Z0-9_-]/g, "_") || "Responden";
      const fileDate = Utilities.formatDate(new Date(), Session.getScriptTimeZone(), "yyyyMMdd_HHmmss");

      if (Array.isArray(data.dokumentasiIzinKerja)) {
        data.dokumentasiIzinKerja.forEach(function(fileObj, idx) {
          if (fileObj && fileObj.base64Data) {
            const origName = fileObj.fileName || ("dokumen_" + (idx + 1) + ".jpg");
            const driveName = fileDate + "_" + safeSigner + "_dok" + (idx + 1) + "_" + origName;
            docLinks.push(saveBase64File_(docFolder, driveName, fileObj.mimeType, fileObj.base64Data));
          } else if (fileObj && fileObj.fileName) {
            docLinks.push(fileObj.fileName);
          }
        });
      }

      if (data.fotoLokasiIzinKerja) {
        const foto = data.fotoLokasiIzinKerja;
        if (foto.base64Data) {
          const origLocName = foto.fileName || "foto_lokasi.jpg";
          const driveLocName = fileDate + "_" + safeSigner + "_lokasi_" + origLocName;
          locationLink = saveBase64File_(locFolder, driveLocName, foto.mimeType, foto.base64Data);
        } else if (foto.fileName) {
          locationLink = foto.fileName;
        }
      }
    }

    const ts = Utilities.formatDate(new Date(), Session.getScriptTimeZone(), "dd/MM/yyyy H:mm:ss");
    const mulaiKerja = normalizeDate_(data.waktuMulaiBekerja);
    const berakhirKerja = normalizeDate_(data.waktuBerakhirBekerja);

    const rowValues = [
      ts,                                // A: Timestamp
      data.departemen || "",             // B: Departemen
      data.namaPenandatangan || "",      // C: Nama Penandatangan
      data.jenisIzinKerja || "",         // D: Jenis Izin Kerja
      data.tingkatPekerjaan || "",       // E: Tingkat Pekerjaan
      data.lokasiPekerjaan || "",        // F: Lokasi Pekerjaan
      data.uraianPekerjaan || "",        // G: Uraian Pekerjaan
      mulaiKerja,                        // H: Waktu Mulai Bekerja
      berakhirKerja,                     // I: Waktu Berakhir Bekerja
      docLinks.join(", "),               // J: Dokumentasi Izin Kerja
      data.keterangan || "",             // K: Keterangan
      "",                                // L: Email Address (dikosongkan)
      locationLink                       // M: Foto Lokasi Izin Kerja
    ];

    const targetRow = findFirstEmptyRow_(sheet);
    sheet.getRange(targetRow, 1, 1, rowValues.length).setValues([rowValues]);

    return jsonResponse_({
      status: "success",
      sheetName: sheet.getName(),
      rowNumber: targetRow,
      timestamp: ts,
      message: "Data berhasil masuk ke Google Sheet (" + sheet.getName() + " baris " + targetRow + ")"
    });
  } catch (err) {
    return jsonResponse_({
      status: "error",
      message: err.toString()
    });
  } finally {
    lock.releaseLock();
  }
}

function mapToSortedArray_(countsMap) {
  return Object.keys(countsMap)
    .map(function(key) {
      return { label: key, count: countsMap[key] };
    })
    .sort(function(a, b) {
      return b.count - a.count;
    });
}

function jsonResponse_(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

function normalizeDate_(value) {
  if (!value) return "";
  return value.toString().replace(/\s*\/\s*/g, "/").trim();
}

function getOrCreateFolder_(folderName) {
  const folders = DriveApp.getFoldersByName(folderName);
  return folders.hasNext() ? folders.next() : DriveApp.createFolder(folderName);
}

function getOrCreateSubFolder_(parentFolder, subFolderName) {
  const folders = parentFolder.getFoldersByName(subFolderName);
  return folders.hasNext() ? folders.next() : parentFolder.createFolder(subFolderName);
}

function saveBase64File_(folder, fileName, mimeType, base64Data) {
  const cleanBase64 = base64Data.toString().replace(/^data:[^;]+;base64,/, "");
  const bytes = Utilities.base64Decode(cleanBase64);
  const blob = Utilities.newBlob(bytes, mimeType || "application/octet-stream", fileName);
  const file = folder.createFile(blob);
  try {
    file.setSharing(DriveApp.Access.ANYONE_WITH_LINK, DriveApp.Permission.VIEW);
  } catch (e) {
    // Abaikan jika kebijakan domain membatasi sharing eksternal
  }
  return "https://drive.google.com/open?id=" + file.getId();
}"""
}
