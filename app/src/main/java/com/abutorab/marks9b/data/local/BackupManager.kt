package com.abutorab.marks9b.data.local

import android.content.Context
import androidx.room.withTransaction
import com.abutorab.marks9b.BuildConfig
import com.abutorab.marks9b.data.local.entity.MarkEntity
import com.abutorab.marks9b.data.local.entity.StudentEntity
import com.abutorab.marks9b.data.local.entity.SubjectEntity
import com.abutorab.marks9b.data.local.entity.TermEntity
import com.abutorab.marks9b.data.local.entity.YearEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class BackupCounts(
    val years: Int,
    val terms: Int,
    val students: Int,
    val subjects: Int,
    val marks: Int
)

data class BackupPayload(
    val json: String,
    val counts: BackupCounts
)

data class BackupSummary(
    val createdAt: String,
    val formattedCreatedAt: String,
    val appVersionName: String?,
    val counts: BackupCounts
)

data class AutoBackupInfo(
    val file: File,
    val fileName: String,
    val displayDate: String,
    val reason: String,
    val sortTimestampMillis: Long,
    val rawReason: String? = null
)

internal data class BackupRetentionEntry(
    val fileName: String,
    val timestampMillis: Long,
    val reason: String?
)

internal fun selectAutoBackupsToDelete(
    entries: List<BackupRetentionEntry>,
    newestKeepCount: Int,
    protectedDays: Int,
    zone: ZoneId,
    protectedFileName: String?
): Set<String> {
    if (entries.isEmpty()) return emptySet()

    val kept = HashSet<String>()

    // Rule A: keep the newestKeepCount newest backups (newest by timestamp, ties broken by larger fileName)
    entries.sortedWith(
        compareByDescending<BackupRetentionEntry> { it.timestampMillis }
            .thenByDescending { it.fileName }
    ).take(newestKeepCount.coerceAtLeast(0))
        .forEach { kept.add(it.fileName) }

    // Rule B: keep the earliest backup of each of the protectedDays most recent calendar days present
    val byDate = entries.groupBy { entry ->
        Instant.ofEpochMilli(entry.timestampMillis).atZone(zone).toLocalDate()
    }
    byDate.keys.sortedDescending()
        .take(protectedDays.coerceAtLeast(0))
        .forEach { date ->
            byDate[date]
                ?.minWithOrNull(
                    compareBy<BackupRetentionEntry> { it.timestampMillis }
                        .thenBy { it.fileName }
                )
                ?.let { kept.add(it.fileName) }
        }

    // Rule C: keep the newest backup for each non-null reason
    entries.filter { it.reason != null }
        .groupBy { it.reason!! }
        .values
        .forEach { group ->
            group.maxWithOrNull(
                compareBy<BackupRetentionEntry> { it.timestampMillis }
                    .thenBy { it.fileName }
            )?.let { kept.add(it.fileName) }
        }

    // Rule D: never delete protectedFileName
    if (protectedFileName != null) {
        kept.add(protectedFileName)
    }

    return entries.asSequence()
        .map { it.fileName }
        .filterNot { it in kept }
        .toSet()
}

sealed class RestoreResult {
    data class Success(val counts: BackupCounts) : RestoreResult()
    data class Error(val message: String) : RestoreResult()
}

private class BackupValidationException(message: String) : IllegalArgumentException(message)

private data class ValidatedBackup(
    val createdAt: String,
    val appVersionName: String?,
    val counts: BackupCounts,
    val years: List<YearEntity>,
    val terms: List<TermEntity>,
    val students: List<StudentEntity>,
    val subjects: List<SubjectEntity>,
    val marks: List<MarkEntity>
)

class BackupManager(context: Context) {

    private val appContext = context.applicationContext
    private val db: MarksDatabase = MarksDatabase.getDatabase(appContext)

    companion object {
        const val FORMAT_NAME = "MarksHubBackup"
        const val FORMAT_VERSION = 1
        const val EXPECTED_DB_VERSION = 7
        private const val AUTO_BACKUP_DIR = "auto_backups"
        private const val RECENT_BACKUPS_TO_KEEP = 12
        private const val DAYS_TO_PROTECT = 7

        private val SUGGESTED_NAME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")
        private val AUTO_BACKUP_TS_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
        private val DISPLAY_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        private val AUTO_FILE_REGEX = Regex("^auto-(\\d{4}-\\d{2}-\\d{2})-(\\d{6})-(.+)\\.json$")

        fun suggestedBackupFileName(): String =
            "MarksHub-backup-${LocalDateTime.now().format(SUGGESTED_NAME_FORMATTER)}.json"
    }

    suspend fun createBackupJson(): String = createBackupPayload().json

    suspend fun createBackupPayload(): BackupPayload = withContext(Dispatchers.IO) {
        val years = db.yearDao().getAllYearsOnce()
        val terms = db.termDao().getAllTermsOnce()
        val students = db.studentDao().getAllStudentsOnce()
        val subjects = db.subjectDao().getAllSubjectsOnce()
        val marks = db.markDao().getAllMarksOnce()

        val counts = BackupCounts(
            years = years.size,
            terms = terms.size,
            students = students.size,
            subjects = subjects.size,
            marks = marks.size
        )

        val countsJson = JSONObject().apply {
            put("years", counts.years)
            put("terms", counts.terms)
            put("students", counts.students)
            put("subjects", counts.subjects)
            put("marks", counts.marks)
        }

        val yearsArray = JSONArray().apply {
            years.forEach { y ->
                put(JSONObject().apply {
                    put("id", y.id)
                    put("label", y.label)
                    put("sheetId", y.sheetId ?: JSONObject.NULL)
                })
            }
        }

        val termsArray = JSONArray().apply {
            terms.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("yearId", t.yearId)
                    put("label", t.label)
                    put("examPeriod", t.examPeriod)
                })
            }
        }

        val studentsArray = JSONArray().apply {
            students.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("yearId", s.yearId)
                    put("roll", s.roll)
                    put("name", s.name)
                    put("religion", s.religion)
                    put("group", s.group)
                    put("optionalType", s.optionalType)
                })
            }
        }

        val subjectsArray = JSONArray().apply {
            subjects.forEach { sub ->
                put(JSONObject().apply {
                    put("id", sub.id)
                    put("termId", sub.termId)
                    put("name", sub.name)
                    put("sheetTabName", sub.sheetTabName)
                    put("sheetRole", sub.sheetRole)
                    put("applicabilityType", sub.applicabilityType)
                    put("applicabilityValue", sub.applicabilityValue ?: JSONObject.NULL)
                    put("fullMarks", sub.fullMarks)
                    put("mcqMax", sub.mcqMax ?: JSONObject.NULL)
                    put("writtenMax", sub.writtenMax ?: JSONObject.NULL)
                    put("practicalMax", sub.practicalMax ?: JSONObject.NULL)
                })
            }
        }

        val marksArray = JSONArray().apply {
            marks.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    put("studentId", m.studentId)
                    put("subjectId", m.subjectId)
                    put("mcqMarks", m.mcqMarks ?: JSONObject.NULL)
                    put("writtenMarks", m.writtenMarks ?: JSONObject.NULL)
                    put("practicalMarks", m.practicalMarks ?: JSONObject.NULL)
                    put("isSynced", m.isSynced)
                })
            }
        }

        val root = JSONObject().apply {
            put("format", FORMAT_NAME)
            put("formatVersion", FORMAT_VERSION)
            put("dbVersion", EXPECTED_DB_VERSION)
            put("appVersionName", BuildConfig.VERSION_NAME)
            put("createdAt", OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
            put("counts", countsJson)
            put("years", yearsArray)
            put("terms", termsArray)
            put("students", studentsArray)
            put("subjects", subjectsArray)
            put("marks", marksArray)
        }

        BackupPayload(json = root.toString(2), counts = counts)
    }

    suspend fun validateAndSummarize(json: String): Result<BackupSummary> = withContext(Dispatchers.IO) {
        try {
            val validated = parseAndValidateBackup(json)
            Result.success(
                BackupSummary(
                    createdAt = validated.createdAt,
                    formattedCreatedAt = formatIsoDateTime(validated.createdAt),
                    appVersionName = validated.appVersionName,
                    counts = validated.counts
                )
            )
        } catch (e: Exception) {
            ErrorLog.log("Backup", "validateAndSummarize failed: ${e.message ?: e::class.java.simpleName}", e)
            Result.failure(Exception(e.message ?: "Invalid backup file.", e))
        }
    }

    suspend fun restoreFromJson(json: String): RestoreResult = withContext(Dispatchers.IO) {
        val validated = try {
            parseAndValidateBackup(json)
        } catch (e: Exception) {
            ErrorLog.log("Backup", "restoreFromJson validation failed: ${e.message ?: e::class.java.simpleName}", e)
            return@withContext RestoreResult.Error(e.message ?: "Invalid backup file.")
        }

        return@withContext try {
            db.withTransaction {
                db.yearDao().deleteAll()
                if (validated.years.isNotEmpty()) {
                    db.yearDao().insertAll(validated.years)
                }
                if (validated.terms.isNotEmpty()) {
                    db.termDao().insertAll(validated.terms)
                }
                if (validated.students.isNotEmpty()) {
                    db.studentDao().insertAll(validated.students)
                }
                if (validated.subjects.isNotEmpty()) {
                    db.subjectDao().insertAll(validated.subjects)
                }
                if (validated.marks.isNotEmpty()) {
                    db.markDao().insertAll(validated.marks)
                }
            }
            RestoreResult.Success(validated.counts)
        } catch (e: Exception) {
            ErrorLog.log("Backup", "restoreFromJson failed: ${e.message ?: e::class.java.simpleName}", e)
            RestoreResult.Error("Failed to restore database: ${e.message ?: "Unknown database error"}")
        }
    }

    suspend fun saveAutoBackup(reason: String = "before-restore"): Result<File> =
        autoBackup(reason)

    suspend fun autoBackup(reason: String): Result<File> = withContext(Dispatchers.IO) {
        try {
            val dir = File(appContext.filesDir, AUTO_BACKUP_DIR)
            if (!dir.exists() && !dir.mkdirs()) {
                val err = IllegalStateException("Could not create auto-backup folder.")
                ErrorLog.log("Backup", "autoBackup($reason) failed: ${err.message}", err)
                return@withContext Result.failure(err)
            }
            val safeReason = reason.lowercase()
                .replace(Regex("[^a-z0-9_-]"), "-")
                .trim('-')
                .ifEmpty { "backup" }
            val timestamp = LocalDateTime.now().format(AUTO_BACKUP_TS_FORMATTER)
            val targetFile = File(dir, "auto-$timestamp-$safeReason.json")
            val tempFile = File(dir, "${targetFile.name}.tmp")

            val json = createBackupJson()
            tempFile.writeText(json, Charsets.UTF_8)
            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            pruneOldAutoBackups(dir, keepFile = targetFile)
            Result.success(targetFile)
        } catch (e: Exception) {
            ErrorLog.log("Backup", "autoBackup($reason) exception: ${e.message ?: e::class.java.simpleName}", e)
            Result.failure(Exception(e.message ?: "Unknown error", e))
        }
    }

    suspend fun ensureDailyAutoBackup(): Result<File?> = withContext(Dispatchers.IO) {
        val dir = File(appContext.filesDir, AUTO_BACKUP_DIR)
        val todayPrefix = "auto-${java.time.LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)}-"
        val hasTodayBackup = dir.exists() && dir.isDirectory && (dir.listFiles { file ->
            file.isFile && file.name.startsWith(todayPrefix) && file.name.endsWith(".json")
        }?.isNotEmpty() == true)
        if (hasTodayBackup) {
            return@withContext Result.success(null)
        }
        autoBackup("daily").map { it }
    }

    private fun pruneOldAutoBackups(dir: File, keepFile: File) {
        val existing = listAutoBackupsInternal(dir)
        val entries = existing.map {
            BackupRetentionEntry(
                fileName = it.fileName,
                timestampMillis = it.sortTimestampMillis,
                reason = it.rawReason
            )
        }
        val toDelete = selectAutoBackupsToDelete(
            entries = entries,
            newestKeepCount = RECENT_BACKUPS_TO_KEEP,
            protectedDays = DAYS_TO_PROTECT,
            zone = ZoneId.systemDefault(),
            protectedFileName = keepFile.name
        )
        if (toDelete.isEmpty()) return
        for (entry in existing) {
            if (entry.fileName in toDelete) {
                runCatching { entry.file.delete() }
                    .onFailure { ErrorLog.log("Backup", "Failed to prune old backup ${entry.file.name}", it) }
            }
        }
    }

    suspend fun listAutoBackups(): List<AutoBackupInfo> = withContext(Dispatchers.IO) {
        val dir = File(appContext.filesDir, AUTO_BACKUP_DIR)
        listAutoBackupsInternal(dir)
    }

    private fun listAutoBackupsInternal(dir: File): List<AutoBackupInfo> {
        if (!dir.exists() || !dir.isDirectory) return emptyList()

        val files = dir.listFiles { file ->
            file.isFile && file.name.endsWith(".json")
        } ?: return emptyList()

        return files.map { file ->
            val match = AUTO_FILE_REGEX.matchEntire(file.name)
            if (match != null) {
                val datePart = match.groupValues[1]
                val timePart = match.groupValues[2]
                val rawReason = match.groupValues[3]
                val parsedLocalDateTime = runCatching {
                    LocalDateTime.parse("$datePart-$timePart", AUTO_BACKUP_TS_FORMATTER)
                }.onFailure {
                    ErrorLog.log("Backup", "Failed to parse auto-backup filename timestamp: ${file.name}", it)
                }.getOrNull()

                val displayDate = parsedLocalDateTime?.format(DISPLAY_DATE_FORMATTER)
                    ?: "$datePart $timePart"
                val millis = parsedLocalDateTime
                    ?.atZone(ZoneId.systemDefault())
                    ?.toInstant()
                    ?.toEpochMilli()
                    ?: file.lastModified()

                AutoBackupInfo(
                    file = file,
                    fileName = file.name,
                    displayDate = displayDate,
                    reason = formatReason(rawReason),
                    sortTimestampMillis = millis,
                    rawReason = rawReason
                )
            } else {
                val fallbackDate = LocalDateTime.ofInstant(
                    Instant.ofEpochMilli(file.lastModified()),
                    ZoneId.systemDefault()
                ).format(DISPLAY_DATE_FORMATTER)
                AutoBackupInfo(
                    file = file,
                    fileName = file.name,
                    displayDate = fallbackDate,
                    reason = "Automatic backup",
                    sortTimestampMillis = file.lastModified()
                )
            }
        }.sortedWith(
            compareByDescending<AutoBackupInfo> { it.sortTimestampMillis }
                .thenByDescending { it.file.lastModified() }
                .thenByDescending { it.fileName }
        )
    }

    suspend fun readAutoBackup(file: File): Result<String> = withContext(Dispatchers.IO) {
        try {
            Result.success(file.readText(Charsets.UTF_8))
        } catch (e: Exception) {
            ErrorLog.log("Backup", "readAutoBackup(${file.name}) failed: ${e.message ?: e::class.java.simpleName}", e)
            Result.failure(Exception("Failed to read automatic backup: ${e.message ?: "Unknown error"}", e))
        }
    }

    private fun parseAndValidateBackup(json: String): ValidatedBackup {
        if (json.isBlank()) {
            throw BackupValidationException("Backup file is empty.")
        }

        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw BackupValidationException("Backup file is not valid JSON.")
        }

        val format = optNullableString(root, "format", "Backup header")
        if (format != FORMAT_NAME) {
            throw BackupValidationException("Unrecognized backup format (${format ?: "missing"}).")
        }

        val formatVersion = requireInt(root, "formatVersion", "Backup header")
        if (formatVersion != FORMAT_VERSION) {
            throw BackupValidationException("Unsupported backup format version ($formatVersion).")
        }

        val dbVersion = requireInt(root, "dbVersion", "Backup header")
        if (dbVersion != EXPECTED_DB_VERSION) {
            throw BackupValidationException(
                "Incompatible database version ($dbVersion). Expected version $EXPECTED_DB_VERSION."
            )
        }

        val createdAt = optNullableString(root, "createdAt", "Backup header") ?: "Unknown date"
        val appVersionName = optNullableString(root, "appVersionName", "Backup header")

        val yearsArr = requireArray(root, "years")
        val termsArr = requireArray(root, "terms")
        val studentsArr = requireArray(root, "students")
        val subjectsArr = requireArray(root, "subjects")
        val marksArr = requireArray(root, "marks")

        val years = ArrayList<YearEntity>(yearsArr.length())
        val yearIds = HashSet<Int>(yearsArr.length())
        for (i in 0 until yearsArr.length()) {
            val desc = "years[$i]"
            val obj = yearsArr.optJSONObject(i) ?: throw BackupValidationException("$desc must be an object.")
            val id = requirePositiveId(obj, "id", desc)
            if (!yearIds.add(id)) throw BackupValidationException("Duplicate year id $id.")
            years.add(
                YearEntity(
                    id = id,
                    label = requireString(obj, "label", desc),
                    sheetId = optNullableString(obj, "sheetId", desc)
                )
            )
        }

        val terms = ArrayList<TermEntity>(termsArr.length())
        val termIds = HashSet<Int>(termsArr.length())
        for (i in 0 until termsArr.length()) {
            val desc = "terms[$i]"
            val obj = termsArr.optJSONObject(i) ?: throw BackupValidationException("$desc must be an object.")
            val id = requirePositiveId(obj, "id", desc)
            if (!termIds.add(id)) throw BackupValidationException("Duplicate term id $id.")
            val yearId = requirePositiveId(obj, "yearId", desc)
            if (yearId !in yearIds) {
                throw BackupValidationException("$desc references missing yearId $yearId.")
            }
            terms.add(
                TermEntity(
                    id = id,
                    yearId = yearId,
                    label = requireString(obj, "label", desc),
                    examPeriod = requireString(obj, "examPeriod", desc)
                )
            )
        }

        val students = ArrayList<StudentEntity>(studentsArr.length())
        val studentIds = HashSet<Int>(studentsArr.length())
        for (i in 0 until studentsArr.length()) {
            val desc = "students[$i]"
            val obj = studentsArr.optJSONObject(i) ?: throw BackupValidationException("$desc must be an object.")
            val id = requirePositiveId(obj, "id", desc)
            if (!studentIds.add(id)) throw BackupValidationException("Duplicate student id $id.")
            val yearId = requirePositiveId(obj, "yearId", desc)
            if (yearId !in yearIds) {
                throw BackupValidationException("$desc references missing yearId $yearId.")
            }
            students.add(
                StudentEntity(
                    id = id,
                    yearId = yearId,
                    roll = requireInt(obj, "roll", desc),
                    name = requireString(obj, "name", desc),
                    religion = requireString(obj, "religion", desc),
                    group = requireString(obj, "group", desc),
                    optionalType = requireString(obj, "optionalType", desc)
                )
            )
        }

        val subjects = ArrayList<SubjectEntity>(subjectsArr.length())
        val subjectIds = HashSet<Int>(subjectsArr.length())
        for (i in 0 until subjectsArr.length()) {
            val desc = "subjects[$i]"
            val obj = subjectsArr.optJSONObject(i) ?: throw BackupValidationException("$desc must be an object.")
            val id = requirePositiveId(obj, "id", desc)
            if (!subjectIds.add(id)) throw BackupValidationException("Duplicate subject id $id.")
            val termId = requirePositiveId(obj, "termId", desc)
            if (termId !in termIds) {
                throw BackupValidationException("$desc references missing termId $termId.")
            }
            subjects.add(
                SubjectEntity(
                    id = id,
                    termId = termId,
                    name = requireString(obj, "name", desc),
                    sheetTabName = requireString(obj, "sheetTabName", desc),
                    sheetRole = requireString(obj, "sheetRole", desc),
                    applicabilityType = requireString(obj, "applicabilityType", desc),
                    applicabilityValue = optNullableString(obj, "applicabilityValue", desc),
                    fullMarks = requireInt(obj, "fullMarks", desc),
                    mcqMax = optNullableInt(obj, "mcqMax", desc),
                    writtenMax = optNullableInt(obj, "writtenMax", desc),
                    practicalMax = optNullableInt(obj, "practicalMax", desc)
                )
            )
        }

        val marks = ArrayList<MarkEntity>(marksArr.length())
        val markIds = HashSet<Int>(marksArr.length())
        val studentSubjectPairs = HashSet<Pair<Int, Int>>(marksArr.length())
        for (i in 0 until marksArr.length()) {
            val desc = "marks[$i]"
            val obj = marksArr.optJSONObject(i) ?: throw BackupValidationException("$desc must be an object.")
            val id = requirePositiveId(obj, "id", desc)
            if (!markIds.add(id)) throw BackupValidationException("Duplicate mark id $id.")
            val studentId = requirePositiveId(obj, "studentId", desc)
            if (studentId !in studentIds) {
                throw BackupValidationException("$desc references missing studentId $studentId.")
            }
            val subjectId = requirePositiveId(obj, "subjectId", desc)
            if (subjectId !in subjectIds) {
                throw BackupValidationException("$desc references missing subjectId $subjectId.")
            }
            if (!studentSubjectPairs.add(studentId to subjectId)) {
                throw BackupValidationException(
                    "Duplicate mark entry for studentId $studentId and subjectId $subjectId."
                )
            }
            marks.add(
                MarkEntity(
                    id = id,
                    studentId = studentId,
                    subjectId = subjectId,
                    mcqMarks = optNullableInt(obj, "mcqMarks", desc),
                    writtenMarks = optNullableInt(obj, "writtenMarks", desc),
                    practicalMarks = optNullableInt(obj, "practicalMarks", desc),
                    isSynced = requireBoolean(obj, "isSynced", desc)
                )
            )
        }

        val counts = BackupCounts(
            years = years.size,
            terms = terms.size,
            students = students.size,
            subjects = subjects.size,
            marks = marks.size
        )

        return ValidatedBackup(
            createdAt = createdAt,
            appVersionName = appVersionName,
            counts = counts,
            years = years,
            terms = terms,
            students = students,
            subjects = subjects,
            marks = marks
        )
    }

    private fun requireArray(root: JSONObject, key: String): JSONArray {
        if (!root.has(key) || root.isNull(key)) {
            throw BackupValidationException("Backup is missing '$key' table.")
        }
        return root.optJSONArray(key)
            ?: throw BackupValidationException("'$key' in backup must be an array.")
    }

    private fun requirePositiveId(obj: JSONObject, key: String, rowDesc: String): Int {
        val value = requireInt(obj, key, rowDesc)
        if (value <= 0) {
            throw BackupValidationException("$rowDesc must have a positive '$key'.")
        }
        return value
    }

    private fun requireInt(obj: JSONObject, key: String, rowDesc: String): Int {
        if (!obj.has(key) || obj.isNull(key)) {
            throw BackupValidationException("$rowDesc is missing '$key'.")
        }
        return when (val raw = obj.get(key)) {
            is Int -> raw
            is Long -> {
                if (raw !in Int.MIN_VALUE..Int.MAX_VALUE) {
                    throw BackupValidationException("$rowDesc has out-of-range integer for '$key'.")
                }
                raw.toInt()
            }
            is Number -> {
                val d = raw.toDouble()
                if (d % 1.0 != 0.0 || d < Int.MIN_VALUE || d > Int.MAX_VALUE) {
                    throw BackupValidationException("$rowDesc has non-integer number for '$key'.")
                }
                raw.toInt()
            }
            else -> throw BackupValidationException("$rowDesc has invalid integer for '$key'.")
        }
    }

    private fun optNullableInt(obj: JSONObject, key: String, rowDesc: String): Int? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return requireInt(obj, key, rowDesc)
    }

    private fun requireString(obj: JSONObject, key: String, rowDesc: String): String {
        if (!obj.has(key) || obj.isNull(key)) {
            throw BackupValidationException("$rowDesc is missing '$key'.")
        }
        val raw = obj.get(key)
        if (raw !is String) {
            throw BackupValidationException("$rowDesc has invalid text for '$key'.")
        }
        return raw
    }

    private fun optNullableString(obj: JSONObject, key: String, rowDesc: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val raw = obj.get(key)
        if (raw !is String) {
            throw BackupValidationException("$rowDesc has invalid text for '$key'.")
        }
        return raw
    }

    private fun requireBoolean(obj: JSONObject, key: String, rowDesc: String): Boolean {
        if (!obj.has(key) || obj.isNull(key)) {
            throw BackupValidationException("$rowDesc is missing '$key'.")
        }
        val raw = obj.get(key)
        if (raw !is Boolean) {
            throw BackupValidationException("$rowDesc has invalid boolean for '$key'.")
        }
        return raw
    }

    private fun formatIsoDateTime(iso: String): String {
        val parsed = runCatching {
            OffsetDateTime.parse(iso)
                .atZoneSameInstant(ZoneId.systemDefault())
                .format(DISPLAY_DATE_FORMATTER)
        }.recoverCatching {
            LocalDateTime.parse(iso).format(DISPLAY_DATE_FORMATTER)
        }.recoverCatching {
            LocalDateTime.ofInstant(Instant.parse(iso), ZoneId.systemDefault())
                .format(DISPLAY_DATE_FORMATTER)
        }
        return parsed.onFailure {
            ErrorLog.log("Backup", "Could not parse backup timestamp '$iso'", it)
        }.getOrElse { iso }
    }

    private fun formatReason(raw: String): String {
        return raw.replace('-', ' ')
            .replace('_', ' ')
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            .ifEmpty { "Automatic backup" }
    }
}
