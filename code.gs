/**
 * Belhar App Backend - Google Apps Script
 *
 * Column Mapping (Teacher & Private sheets):
 * A - Timestamp
 * B - ID (YYMMDDXX)
 * C - Name (Upper Case)
 * D - Mobile (Text)
 * E - School (Upper Case)
 * F - UDISE (Text)
 * G - Type (Upper Case)
 * H - Head (YES/NO)
 *
 * Column Mapping (Cluster sheet):
 * A - CODE
 * B - CLUSTER
 * C - TAGGED
 *
 * Security Config (Imp sheet):
 * B2 - Security Code (Plain Text)
 */

// --- ENTRY POINTS ---

function doGet(e) {
  return handleGet(e);
}

function doPost(e) {
  return handlePost(e);
}

// --- REQUEST HANDLERS SEPARATED BY METHOD ---

function handleGet(e) {
  const action = e && e.parameter ? e.parameter.action : null;
  const ss = SpreadsheetApp.getActiveSpreadsheet();

  if (!action) {
    return sendResponse({ RESULT: "ERROR", MESSAGE: "ACTION PARAMETER MISSING" });
  }

  switch (action) {
    case "read_teacher":
      return handleReadSheet(ss, "Teacher", { fallbackFirstSheet: true, errorPrefix: "READ_TEACHER" });
    case "read_not_teacher":
    case "read_exclamation_teacher":
      return handleReadSheet(ss, "!Teacher", { fallbackFirstSheet: false, errorPrefix: "READ_NOT_TEACHER" });
    case "read_private":
      return handleReadSheet(ss, "Private", { fallbackFirstSheet: false, errorPrefix: "READ_PRIVATE" });
    case "read_private_school":
      return handleReadSheet(ss, "Private School", { fallbackFirstSheet: false, errorPrefix: "READ_PRIVATE_SCHOOL" });
    case "read_school":
      return handleReadSheet(ss, "School", { fallbackFirstSheet: false, errorPrefix: "READ_SCHOOL" });
    case "read_cluster":
      return handleReadSheet(ss, "Cluster", { fallbackFirstSheet: false, errorPrefix: "READ_CLUSTER" });
    default:
      return sendResponse({
        RESULT: "ERROR",
        MESSAGE: "GET METHOD ONLY ALLOWS READ ACTIONS: read_teacher, read_not_teacher, read_private, read_private_school, read_school, read_cluster"
      });
  }
}

function handlePost(e) {
  const params = extractPostParams(e);
  const ss = SpreadsheetApp.getActiveSpreadsheet();

  // --- SECURITY CHECK FROM "Imp" SHEET (CELL B2) ---
  const authCode = (params.security_code || params.code || "").toString().trim();
  const impSheet = ss.getSheetByName("Imp");
  if (!impSheet) {
    return sendResponse({ RESULT: "ERROR", MESSAGE: "IMP SHEET NOT FOUND" });
  }

  const validCode = impSheet.getRange("B2").getValue().toString().trim();
  if (!validCode || authCode !== validCode) {
    return sendResponse({ RESULT: "ERROR", MESSAGE: "INVALID SECURITY CODE" });
  }

  const action = params.action;
  if (!action) {
    return sendResponse({ RESULT: "ERROR", MESSAGE: "ACTION PARAMETER MISSING" });
  }

  // Cluster write action uses the Cluster sheet
  if (action === "update_cluster" || action === "updatecluster") {
    return handleUpdateCluster(params, ss);
  }

  // Private write actions use the Private sheet
  if (action === "add_private" || action === "update_private" || action === "delete_private") {
    const privateSheet = ss.getSheetByName("Private");
    if (!privateSheet) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "PRIVATE SHEET NOT FOUND" });
    }
    switch (action) {
      case "add_private":
        return handleAddRecord(params, privateSheet, "ADD_PRIVATE");
      case "update_private":
        return handleUpdateRecord(params, privateSheet, "UPDATE_PRIVATE");
      case "delete_private":
        return handleDeleteRecord(params, privateSheet, "DELETE_PRIVATE");
    }
  }

  // Not Teacher write actions use the !Teacher sheet
  if (action === "add_not_teacher" || action === "update_not_teacher" || action === "delete_not_teacher") {
    let notTeacherSheet = ss.getSheetByName("!Teacher");
    if (!notTeacherSheet) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "!TEACHER SHEET NOT FOUND" });
    }
    switch (action) {
      case "add_not_teacher":
        return handleAddRecord(params, notTeacherSheet, "ADD_NOT_TEACHER");
      case "update_not_teacher":
        return handleUpdateRecord(params, notTeacherSheet, "UPDATE_NOT_TEACHER");
      case "delete_not_teacher":
        return handleDeleteRecord(params, notTeacherSheet, "DELETE_NOT_TEACHER");
    }
  }

  // Teacher write actions use the Teacher sheet
  if (action === "add_teacher" || action === "update_teacher" || action === "delete_teacher") {
    let teacherSheet = ss.getSheetByName("Teacher");
    if (!teacherSheet) {
      teacherSheet = ss.getSheets()[0];
    }
    if (!teacherSheet) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "TEACHER SHEET NOT FOUND" });
    }

    switch (action) {
      case "add_teacher":
        return handleAddRecord(params, teacherSheet, "ADD_TEACHER");
      case "update_teacher":
        return handleUpdateRecord(params, teacherSheet, "UPDATE_TEACHER");
      case "delete_teacher":
        return handleDeleteRecord(params, teacherSheet, "DELETE_TEACHER");
    }
  }

  return sendResponse({
    RESULT: "ERROR",
    MESSAGE: "POST METHOD ONLY ALLOWS WRITE ACTIONS: add_teacher, update_teacher, delete_teacher, add_not_teacher, update_not_teacher, delete_not_teacher, add_private, update_private, delete_private, update_cluster"
  });
}

// --- READ HANDLER (used by GET) ---

function handleReadSheet(ss, sheetName, options) {
  const opts = options || {};
  const errorPrefix = opts.errorPrefix || ("READ_" + sheetName.toUpperCase());
  try {
    let sheet = ss.getSheetByName(sheetName);
    if (!sheet && sheetName === "Teacher") {
      sheet = ss.getSheetByName("!Teacher");
    }
    if (!sheet && opts.fallbackFirstSheet) {
      sheet = ss.getSheets()[0];
    }
    if (!sheet) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: sheetName.toUpperCase() + " SHEET NOT FOUND" });
    }

    const values = sheet.getDataRange().getValues();
    const dataRows = values.slice(1);
    return sendResponse({
      RESULT: "SUCCESS",
      COUNT: dataRows.length,
      ALL_DATA: dataRows
    });
  } catch (err) {
    return sendResponse({ RESULT: "ERROR", MESSAGE: errorPrefix + " FAILED: " + err.toString().toUpperCase() });
  }
}

// --- SHARED RECORD HANDLERS (Teacher & Private) ---

function handleAddRecord(p, sheet, errorPrefix) {
  const lock = LockService.getScriptLock();
  try {
    lock.waitLock(30000);

    if (!p.mobile) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "MOBILE NUMBER REQUIRED" });
    }

    const currentValues = sheet.getDataRange().getValues();
    const mobileStr = sanitizeTextValue(p.mobile);

    // Duplicate mobile check
    const isDuplicate = currentValues.some(
      (row, index) => index > 0 && row[3] && sanitizeTextValue(row[3]) === mobileStr
    );

    if (isDuplicate) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "DUPLICATE MOBILE NUMBER" });
    }

    // ID Generation (YYMMDDXX) based on highest sequence number today
    const now = new Date();
    const datePrefix = Utilities.formatDate(now, Session.getScriptTimeZone(), "yyMMdd");
    let maxSeq = 0;

    for (let j = 1; j < currentValues.length; j++) {
      const existingId = currentValues[j][1] ? currentValues[j][1].toString().trim() : "";
      if (existingId.startsWith(datePrefix) && existingId.length >= 8) {
        const seq = parseInt(existingId.slice(6), 10);
        if (!isNaN(seq) && seq > maxSeq) {
          maxSeq = seq;
        }
      }
    }

    const customId = datePrefix + (maxSeq + 1).toString().padStart(2, "0");
    const udiseStr = sanitizeTextValue(p.udise || "");

    const newRow = [
      now,
      customId,
      (p.name || "").toString().trim().toUpperCase(),
      mobileStr,
      (p.school || "").toString().trim().toUpperCase(),
      udiseStr,
      (p.type || "").toString().trim().toUpperCase(),
      (p.head || "").toString().trim().toUpperCase()
    ];

    sheet.appendRow(newRow);
    const newRowIndex = sheet.getLastRow();
    applyTextFormatToRecordRow(sheet, newRowIndex);

    return sendResponse({ RESULT: "SUCCESS", STATUS: "ADDED", ID: customId.toUpperCase() });
  } catch (err) {
    return sendResponse({ RESULT: "ERROR", MESSAGE: errorPrefix + " FAILED: " + err.toString().toUpperCase() });
  } finally {
    lock.releaseLock();
  }
}

function handleUpdateRecord(data, sheet, errorPrefix) {
  const lock = LockService.getScriptLock();
  try {
    lock.waitLock(30000);

    const idToUpdate = data.id;
    if (!idToUpdate) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "ID PARAMETER MISSING" });
    }

    const values = sheet.getDataRange().getValues();
    const idStr = idToUpdate.toString().trim();
    let rowIndex = -1;
    let existingRowData = null;

    for (let i = 1; i < values.length; i++) {
      if (values[i][1] && values[i][1].toString().trim() === idStr) {
        rowIndex = i + 1;
        existingRowData = values[i];
        break;
      }
    }

    if (rowIndex === -1) {
      return sendResponse({ RESULT: "ERROR", STATUS: "ID_NOT_FOUND", MESSAGE: "ID NOT FOUND" });
    }

    const nextMobile = data.mobile !== undefined
      ? sanitizeTextValue(data.mobile)
      : sanitizeTextValue(existingRowData[3]);

    if (!nextMobile) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "MOBILE NUMBER REQUIRED" });
    }

    // Duplicate mobile check against all other rows
    const isDuplicateMobile = values.some((row, idx) => {
      if (idx === 0 || (idx + 1) === rowIndex) return false;
      return row[3] && sanitizeTextValue(row[3]) === nextMobile;
    });

    if (isDuplicateMobile) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "DUPLICATE MOBILE NUMBER" });
    }

    const nextUdise = data.udise !== undefined
      ? sanitizeTextValue(data.udise)
      : sanitizeTextValue(existingRowData[5]);

    const updateTime = new Date();
    const updatedRowData = [
      updateTime,
      existingRowData[1],
      data.name !== undefined ? (data.name || "").toString().trim().toUpperCase() : existingRowData[2],
      nextMobile,
      data.school !== undefined ? (data.school || "").toString().trim().toUpperCase() : existingRowData[4],
      nextUdise,
      data.type !== undefined ? (data.type || "").toString().trim().toUpperCase() : existingRowData[6],
      data.head !== undefined ? (data.head || "").toString().trim().toUpperCase() : existingRowData[7]
    ];

    sheet.getRange(rowIndex, 1, 1, updatedRowData.length).setValues([updatedRowData]);
    applyTextFormatToRecordRow(sheet, rowIndex);

    return sendResponse({ RESULT: "SUCCESS", STATUS: "UPDATED", ID: idStr.toUpperCase() });
  } catch (err) {
    return sendResponse({ RESULT: "ERROR", MESSAGE: errorPrefix + " FAILED: " + err.toString().toUpperCase() });
  } finally {
    lock.releaseLock();
  }
}

function handleDeleteRecord(params, sheet, errorPrefix) {
  const lock = LockService.getScriptLock();
  try {
    lock.waitLock(30000);

    const idToDelete = params ? params.id : null;
    if (!idToDelete) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "ID PARAMETER MISSING" });
    }

    const values = sheet.getDataRange().getValues();
    const idStr = idToDelete.toString().trim();

    for (let i = values.length - 1; i >= 1; i--) {
      if (values[i][1] && values[i][1].toString().trim() === idStr) {
        sheet.deleteRow(i + 1);
        return sendResponse({ RESULT: "SUCCESS", STATUS: "DELETED", ID: idStr.toUpperCase() });
      }
    }

    return sendResponse({ RESULT: "ERROR", STATUS: "ID_NOT_FOUND", MESSAGE: "ID NOT FOUND" });
  } catch (err) {
    return sendResponse({ RESULT: "ERROR", MESSAGE: errorPrefix + " FAILED: " + err.toString().toUpperCase() });
  } finally {
    lock.releaseLock();
  }
}

// --- CLUSTER WRITE HANDLER ---

function handleUpdateCluster(p, ss) {
  const lock = LockService.getScriptLock();
  try {
    lock.waitLock(30000);

    const spreadsheet = (ss && typeof ss.getSheetByName === "function")
      ? ss
      : SpreadsheetApp.getActiveSpreadsheet();
    const clusterSheet = spreadsheet.getSheetByName("Cluster");

    if (!clusterSheet) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "CLUSTER SHEET NOT FOUND" });
    }

    const codeToFind = (p.cluster_code || (p.security_code ? p.code : "") || "").toString().trim();
    if (!codeToFind) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "CLUSTER CODE PARAMETER MISSING" });
    }

    if (p.tagged === undefined) {
      return sendResponse({ RESULT: "ERROR", MESSAGE: "TAGGED PARAMETER MISSING" });
    }

    const values = clusterSheet.getDataRange().getValues();
    let rowIndex = -1;

    for (let i = 1; i < values.length; i++) {
      const rowCode = values[i][0] ? values[i][0].toString().trim() : "";
      if (rowCode === codeToFind) {
        rowIndex = i + 1;
        break;
      }
    }

    if (rowIndex === -1) {
      return sendResponse({ RESULT: "ERROR", STATUS: "CODE_NOT_FOUND", MESSAGE: "CLUSTER CODE NOT FOUND" });
    }

    const newTaggedValue = p.tagged.toString().trim().toUpperCase();
    clusterSheet.getRange(rowIndex, 3).setValue(newTaggedValue);

    return sendResponse({
      RESULT: "SUCCESS",
      STATUS: "CLUSTER_UPDATED",
      CODE: codeToFind,
      TAGGED: newTaggedValue
    });
  } catch (err) {
    return sendResponse({ RESULT: "ERROR", MESSAGE: "UPDATECLUSTER FAILED: " + err.toString().toUpperCase() });
  } finally {
    lock.releaseLock();
  }
}

// --- UTILITY ---

function extractPostParams(e) {
  let bodyParams = {};
  if (e && e.postData && e.postData.contents) {
    try {
      const parsed = JSON.parse(e.postData.contents);
      if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
        bodyParams = parsed;
      }
    } catch (err) {
      // Ignore non-JSON body and rely on URL/form parameters
    }
  }
  const queryOrFormParams = (e && e.parameter) ? e.parameter : {};
  return Object.assign({}, bodyParams, queryOrFormParams);
}

function sanitizeTextValue(val) {
  if (val === null || val === undefined) return "";
  return val.toString().replace(/^'+/, "").trim();
}

function applyTextFormatToRecordRow(sheet, rowIndex) {
  // Column D (4) = Mobile, Column F (6) = UDISE
  sheet.getRange(rowIndex, 4).setNumberFormat("@");
  sheet.getRange(rowIndex, 6).setNumberFormat("@");
}

function sendResponse(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}
