package com.abutorab.marks9b.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.abutorab.marks9b.data.local.entity.*
import com.abutorab.marks9b.data.repository.MarksRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

import android.content.Context
import com.abutorab.marks9b.data.local.ErrorLog
import com.abutorab.marks9b.data.local.PreferencesHelper
import com.abutorab.marks9b.data.remote.SheetsSyncService
import com.abutorab.marks9b.ui.screens.MAX_REASONABLE_ROLL
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

data class ActiveTermContext(
    val yearId: Int, val yearLabel: String,
    val termId: Int, val termLabel: String, val examPeriod: String,
    val studentCount: Int, val subjectCount: Int
)

data class CsvImportResult(
    val added: Int = 0,
    val skippedDuplicate: Int = 0,
    val skippedInvalid: Int = 0,
    val errorMessage: String? = null
)

data class SyncState(
    val running: Boolean = false,
    val subjectId: Int? = null,
    val progress: Pair<Int, Int>? = null,
    val message: String? = null
)

class MarksViewModel(
    application: Application,
    private val repository: MarksRepository
) : AndroidViewModel(application) {

    @kotlinx.coroutines.ExperimentalCoroutinesApi
    fun getActiveTermContext(context: Context): Flow<ActiveTermContext?> {
        val lastTermId = PreferencesHelper.getLastOpenedTerm(context) ?: return flowOf(null)
        return getTermById(lastTermId).flatMapLatest { term ->
            if (term == null) return@flatMapLatest flowOf(null)
            combine(
                getYearById(term.yearId),
                getStudentsForYear(term.yearId),
                getSubjectsForTerm(term.id)
            ) { year, students, subjects ->
                if (year == null) null
                else ActiveTermContext(
                    yearId = year.id,
                    yearLabel = year.label,
                    termId = term.id,
                    termLabel = term.label,
                    examPeriod = term.examPeriod,
                    studentCount = students.size,
                    subjectCount = subjects.size
                )
            }
        }
    }

    fun getAllYears(): Flow<List<YearEntity>> = repository.getAllYears()
    fun getYearById(yearId: Int): Flow<YearEntity?> = repository.getYearById(yearId)
    fun insertYear(label: String, sheetId: String?) = viewModelScope.launch { repository.insertYear(YearEntity(label = label, sheetId = sheetId)) }
    fun updateYear(year: YearEntity) = viewModelScope.launch { repository.updateYear(year) }
    fun deleteYear(year: YearEntity) = viewModelScope.launch { repository.deleteYear(year) }

    fun getTermsForYear(yearId: Int): Flow<List<TermEntity>> = repository.getTermsForYear(yearId)
    fun getTermById(termId: Int): Flow<TermEntity?> = repository.getTermById(termId)
    fun insertTerm(yearId: Int, label: String, examPeriod: String) = viewModelScope.launch {
        val termId = repository.insertTerm(TermEntity(yearId = yearId, label = label, examPeriod = examPeriod))
        com.abutorab.marks9b.data.local.entity.SubjectCatalog.subjects.forEach { data ->
            repository.insertSubject(
                SubjectEntity(
                    termId = termId.toInt(),
                    name = data.name,
                    sheetTabName = data.sheetTabName,
                    sheetRole = data.sheetRole,
                    applicabilityType = data.applicabilityType,
                    applicabilityValue = data.applicabilityValue,
                    fullMarks = data.fullMarks,
                    mcqMax = data.mcqMax,
                    writtenMax = data.writtenMax,
                    practicalMax = data.practicalMax
                )
            )
        }
    }
    fun updateTerm(term: TermEntity) = viewModelScope.launch { repository.updateTerm(term) }
    fun deleteTerm(term: TermEntity) = viewModelScope.launch { repository.deleteTerm(term) }

    fun getStudentsForYear(yearId: Int): Flow<List<StudentEntity>> = repository.getStudentsForYear(yearId)
    fun insertStudent(student: StudentEntity) = viewModelScope.launch { repository.insertStudent(student) }
    fun updateStudent(student: StudentEntity) = viewModelScope.launch { repository.updateStudent(student) }
    fun deleteStudent(student: StudentEntity) = viewModelScope.launch { repository.deleteStudent(student) }

    fun getSubjectsForTerm(termId: Int): Flow<List<SubjectEntity>> = repository.getSubjectsForTerm(termId)
    fun insertSubject(subject: SubjectEntity) = viewModelScope.launch { repository.insertSubject(subject) }
    fun updateSubject(subject: SubjectEntity) = viewModelScope.launch { repository.updateSubject(subject) }
    fun deleteSubject(subject: SubjectEntity) = viewModelScope.launch { repository.deleteSubject(subject) }

    fun getMarksForSubject(subjectId: Int): Flow<List<MarkEntity>> = repository.getMarksForSubject(subjectId)
    fun getMarksForTerm(termId: Int): Flow<List<MarkEntity>> = repository.getMarksForTerm(termId)
    fun saveMark(mark: MarkEntity) = viewModelScope.launch { 
        repository.saveMark(mark) 
    }

    fun saveMarks(marks: List<MarkEntity>) = viewModelScope.launch {
        repository.saveMarks(marks)
    }

    fun markSyncedIfUnchanged(id: Int, mcq: Int?, written: Int?, practical: Int?) = viewModelScope.launch {
        repository.markSyncedIfUnchanged(id, mcq, written, practical)
    }

    fun markYearAsUnsynced(yearId: Int) = viewModelScope.launch {
        repository.markYearAsUnsynced(yearId)
    }

    private val _syncState = MutableStateFlow(SyncState())
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _skippedImportMessages = MutableStateFlow<Pair<Int, List<String>>?>(null)
    val skippedImportMessages: StateFlow<Pair<Int, List<String>>?> = _skippedImportMessages.asStateFlow()

    fun clearSyncMessage() {
        _syncState.value = _syncState.value.copy(message = null)
    }

    fun clearSkippedImportMessages() {
        _skippedImportMessages.value = null
    }

    fun exportSubject(
        sheetId: String,
        examPeriod: String,
        subject: SubjectEntity,
        filteredStudents: List<StudentEntity>,
        marks: List<MarkEntity>
    ) {
        if (_syncState.value.running) return

        val unsyncedMarks = marks.filter { !it.isSynced }
        if (unsyncedMarks.isEmpty()) {
            _syncState.value = SyncState(
                running = false,
                subjectId = subject.id,
                progress = null,
                message = "No new changes to export."
            )
            return
        }

        val sentMarksByRoll = mutableMapOf<Int, MarkEntity>()
        val entries = filteredStudents.mapNotNull { student ->
            val mark = unsyncedMarks.find { it.studentId == student.id }
            if (mark == null) null
            else {
                sentMarksByRoll[student.roll] = mark
                val values = mutableListOf<Any>()
                if (subject.mcqMax != null) values.add(mark.mcqMarks ?: "")
                if (subject.writtenMax != null) values.add(mark.writtenMarks ?: "")
                if (subject.practicalMax != null) values.add(mark.practicalMarks ?: "")
                SheetsSyncService.ExportEntry(student.roll, student.name, values)
            }
        }

        var componentCount = 0
        if (subject.mcqMax != null) componentCount++
        if (subject.writtenMax != null) componentCount++
        if (subject.practicalMax != null) componentCount++

        val startColumn = if (examPeriod == ExamPeriod.MID_TERM.name) {
            3
        } else {
            3 + componentCount
        }

        _syncState.value = SyncState(
            running = true,
            subjectId = subject.id,
            progress = Pair(0, entries.size),
            message = null
        )

        viewModelScope.launch {
            val result = try {
                SheetsSyncService.exportSubjectMarks(
                    sheetId = sheetId,
                    tabName = subject.sheetTabName,
                    startColumn = startColumn,
                    entries = entries,
                    onChunkDone = { sent ->
                        sent.forEach { entry ->
                            sentMarksByRoll[entry.roll]?.let { mark ->
                                repository.markSyncedIfUnchanged(
                                    id = mark.id,
                                    mcq = mark.mcqMarks,
                                    written = mark.writtenMarks,
                                    practical = mark.practicalMarks
                                )
                            }
                        }
                    },
                    onProgress = { current, total ->
                        _syncState.value = _syncState.value.copy(
                            progress = Pair(current, total)
                        )
                    }
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                _syncState.value = SyncState()
                throw e
            } catch (e: Exception) {
                ErrorLog.log("Export", "exportSubject failed for ${subject.name}: ${e.message ?: e::class.java.simpleName}", e)
                Result.failure(e)
            }

            val message = if (result.isSuccess) {
                "Exported ${result.getOrNull()} students successfully"
            } else {
                result.exceptionOrNull()?.message ?: "Export failed"
            }
            _syncState.value = SyncState(
                running = false,
                subjectId = subject.id,
                progress = null,
                message = message
            )
        }
    }

    fun importSubject(
        sheetId: String,
        examPeriod: String,
        subject: SubjectEntity,
        filteredStudents: List<StudentEntity>,
        keepUnexported: Boolean
    ) {
        if (_syncState.value.running) return

        _skippedImportMessages.value = null
        _syncState.value = SyncState(
            running = true,
            subjectId = subject.id,
            progress = null,
            message = null
        )

        viewModelScope.launch {
            try {
                val backupResult = backupManager().autoBackup("before-import")
                if (backupResult.isFailure) {
                    _syncState.value = SyncState(
                        running = false,
                        subjectId = subject.id,
                        progress = null,
                        message = "Automatic backup failed, so nothing was changed: ${backupResult.exceptionOrNull()?.message ?: "Unknown error"}"
                    )
                    return@launch
                }

                val componentCount = listOf(subject.mcqMax, subject.writtenMax, subject.practicalMax).count { it != null }
                val startColumn = if (examPeriod == ExamPeriod.MID_TERM.name) {
                    3
                } else {
                    3 + componentCount
                }

                val result = SheetsSyncService.importSubjectMarks(sheetId, subject.sheetTabName, startColumn, componentCount)
                if (result.isSuccess) {
                    var updatedCount = 0
                    var unchangedCount = 0
                    var skippedCount = 0
                    val currentMarksByStudent = repository.getMarksForSubjectOnce(subject.id).associateBy { it.studentId }
                    val marksToSave = mutableListOf<MarkEntity>()
                    val invalidMessages = mutableListOf<String>()

                    result.getOrNull()?.forEach { entry ->
                        val student = filteredStudents.find { it.roll == entry.roll }
                        if (student != null) {
                            val existingMark = currentMarksByStudent[student.id]
                            if (keepUnexported && existingMark != null && !existingMark.isSynced) {
                                skippedCount++
                                return@forEach
                            }
                            var newMcq = existingMark?.mcqMarks
                            var newWritten = existingMark?.writtenMarks
                            var newPractical = existingMark?.practicalMarks

                            val invalidByIndex = entry.invalid.groupBy { it.componentIndex }
                            var idx = 0
                            if (subject.mcqMax != null) {
                                val max = subject.mcqMax
                                invalidByIndex[idx]?.forEach { cell ->
                                    invalidMessages.add("Roll ${entry.roll} — MCQ: '${cell.raw}' (allowed 0–$max)")
                                }
                                entry.values.getOrNull(idx)?.let { value ->
                                    if (value in 0..max) {
                                        newMcq = value
                                    } else {
                                        invalidMessages.add("Roll ${entry.roll} — MCQ: '$value' (allowed 0–$max)")
                                    }
                                }
                                idx++
                            }
                            if (subject.writtenMax != null) {
                                val max = subject.writtenMax
                                invalidByIndex[idx]?.forEach { cell ->
                                    invalidMessages.add("Roll ${entry.roll} — CQ: '${cell.raw}' (allowed 0–$max)")
                                }
                                entry.values.getOrNull(idx)?.let { value ->
                                    if (value in 0..max) {
                                        newWritten = value
                                    } else {
                                        invalidMessages.add("Roll ${entry.roll} — CQ: '$value' (allowed 0–$max)")
                                    }
                                }
                                idx++
                            }
                            if (subject.practicalMax != null) {
                                val max = subject.practicalMax
                                invalidByIndex[idx]?.forEach { cell ->
                                    invalidMessages.add("Roll ${entry.roll} — Prac: '${cell.raw}' (allowed 0–$max)")
                                }
                                entry.values.getOrNull(idx)?.let { value ->
                                    if (value in 0..max) {
                                        newPractical = value
                                    } else {
                                        invalidMessages.add("Roll ${entry.roll} — Prac: '$value' (allowed 0–$max)")
                                    }
                                }
                                idx++
                            }
                            entry.invalid.filter { it.componentIndex !in 0 until idx }.forEach { cell ->
                                invalidMessages.add("Roll ${entry.roll} — Column ${cell.componentIndex + 1}: '${cell.raw}'")
                            }

                            val hasValueChanged = newMcq != existingMark?.mcqMarks ||
                                newWritten != existingMark?.writtenMarks ||
                                newPractical != existingMark?.practicalMarks
                            if (hasValueChanged) {
                                marksToSave.add(
                                    MarkEntity(
                                        id = existingMark?.id ?: 0,
                                        studentId = student.id,
                                        subjectId = subject.id,
                                        mcqMarks = newMcq,
                                        writtenMarks = newWritten,
                                        practicalMarks = newPractical,
                                        isSynced = true
                                    )
                                )
                                updatedCount++
                            } else {
                                unchangedCount++
                            }
                        }
                    }
                    if (marksToSave.isNotEmpty()) {
                        repository.saveMarks(marksToSave)
                    }
                    if (invalidMessages.isNotEmpty()) {
                        _skippedImportMessages.value = subject.id to invalidMessages
                    }
                    val message = if (keepUnexported) {
                        "Import done: $updatedCount updated, $unchangedCount unchanged, $skippedCount skipped (not exported yet)"
                    } else {
                        "Import done: $updatedCount updated, $unchangedCount unchanged"
                    }
                    _syncState.value = SyncState(
                        running = false,
                        subjectId = subject.id,
                        progress = null,
                        message = message
                    )
                } else {
                    _syncState.value = SyncState(
                        running = false,
                        subjectId = subject.id,
                        progress = null,
                        message = result.exceptionOrNull()?.message ?: "Import failed"
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _syncState.value = SyncState()
                throw e
            } catch (e: Exception) {
                ErrorLog.log("Import", "importSubject failed for ${subject.name}: ${e.message ?: e::class.java.simpleName}", e)
                _syncState.value = SyncState(
                    running = false,
                    subjectId = subject.id,
                    progress = null,
                    message = e.message ?: "Import failed"
                )
            }
        }
    }

    suspend fun importStudentsFromCsv(
        yearId: Int,
        uri: android.net.Uri,
        context: Context
    ): CsvImportResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext CsvImportResult(errorMessage = "Could not open the selected CSV file.")
            val rawLines = stream.bufferedReader(Charsets.UTF_8).use { it.readLines() }
            val lines = rawLines
                .map { it.removePrefix("\uFEFF") }
                .filter { it.isNotBlank() }

            if (lines.size <= 1) {
                return@withContext CsvImportResult(added = 0, skippedDuplicate = 0, skippedInvalid = 0)
            }

            val validReligions = Religion.values().map { it.code }.toSet()
            val validGroups = StudentGroup.values().map { it.code }.toSet()
            val validOptionals = OptionalType.values().map { it.code }.toSet()

            val existingStudents = repository.getStudentsForYear(yearId).first()
            val seenRolls = existingStudents.map { it.roll }.toMutableSet()

            var added = 0
            var skippedDuplicate = 0
            var skippedInvalid = 0

            for (i in 1 until lines.size) {
                val parts = parseCsvLine(lines[i])
                if (parts == null || parts.size < 5) {
                    skippedInvalid++
                    continue
                }
                val roll = parts[0].trim().toIntOrNull()
                val name = parts[1].trim()
                val religion = parts[2].trim().uppercase()
                val group = parts[3].trim().uppercase()
                val optional = parts[4].trim().uppercase()

                if (roll == null || roll <= 0 || roll > MAX_REASONABLE_ROLL || name.isBlank() ||
                    religion !in validReligions ||
                    group !in validGroups ||
                    optional !in validOptionals
                ) {
                    skippedInvalid++
                    continue
                }

                if (!seenRolls.add(roll)) {
                    skippedDuplicate++
                    continue
                }

                repository.insertStudent(
                    StudentEntity(
                        yearId = yearId,
                        roll = roll,
                        name = name,
                        religion = religion,
                        group = group,
                        optionalType = optional
                    )
                )
                added++
            }

            CsvImportResult(
                added = added,
                skippedDuplicate = skippedDuplicate,
                skippedInvalid = skippedInvalid
            )
        } catch (e: Exception) {
            ErrorLog.log("CsvImport", "CSV import failed: ${e.message ?: e::class.java.simpleName}", e)
            CsvImportResult(errorMessage = "CSV import failed: ${e.message ?: "Unknown error"}")
        }
    }

    private fun parseCsvLine(line: String): List<String>? {
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var fieldStartedWithQuote = false
        var atFieldStart = true
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    current.append(ch)
                }
            } else {
                when {
                    atFieldStart && ch.isWhitespace() -> {
                        // Skip leading whitespace before an opening quote or value
                    }
                    atFieldStart && ch == '"' -> {
                        inQuotes = true
                        fieldStartedWithQuote = true
                        atFieldStart = false
                    }
                    ch == ',' -> {
                        fields.add(current.toString().trim())
                        current.clear()
                        inQuotes = false
                        fieldStartedWithQuote = false
                        atFieldStart = true
                    }
                    else -> {
                        if (fieldStartedWithQuote && ch.isWhitespace()) {
                            // Ignore trailing whitespace after closing quote
                        } else if (fieldStartedWithQuote) {
                            return null
                        } else {
                            atFieldStart = false
                            current.append(ch)
                        }
                    }
                }
            }
            i++
        }
        if (inQuotes) return null
        fields.add(current.toString().trim())
        return fields
    }

    private var undoAction: (suspend () -> Unit)? = null

    suspend fun snapshotAndDeleteYear(year: YearEntity): Result<Unit> {
        val backupResult = backupManager().autoBackup("before-delete")
        if (backupResult.isFailure) {
            return Result.failure(
                Exception(
                    "Automatic backup failed, so nothing was changed: ${backupResult.exceptionOrNull()?.message ?: "Unknown error"}",
                    backupResult.exceptionOrNull()
                )
            )
        }
        val terms = repository.getTermsForYear(year.id).first()
        val students = repository.getStudentsForYear(year.id).first()
        val subjects = mutableListOf<SubjectEntity>()
        for (term in terms) {
            subjects.addAll(repository.getSubjectsForTerm(term.id).first())
        }
        val marks = repository.getMarksForYearOnce(year.id)
        undoAction = {
            repository.insertYear(year)
            terms.forEach { repository.insertTerm(it) }
            students.forEach { repository.insertStudent(it) }
            subjects.forEach { repository.insertSubject(it) }
            if (marks.isNotEmpty()) {
                repository.saveMarks(marks)
            }
        }
        repository.deleteYear(year)
        return Result.success(Unit)
    }

    suspend fun snapshotAndDeleteTerm(term: TermEntity): Result<Unit> {
        val backupResult = backupManager().autoBackup("before-delete")
        if (backupResult.isFailure) {
            return Result.failure(
                Exception(
                    "Automatic backup failed, so nothing was changed: ${backupResult.exceptionOrNull()?.message ?: "Unknown error"}",
                    backupResult.exceptionOrNull()
                )
            )
        }
        val subjects = repository.getSubjectsForTerm(term.id).first()
        val marks = repository.getMarksForTermOnce(term.id)
        undoAction = {
            repository.insertTerm(term)
            subjects.forEach { repository.insertSubject(it) }
            if (marks.isNotEmpty()) {
                repository.saveMarks(marks)
            }
        }
        repository.deleteTerm(term)
        return Result.success(Unit)
    }

    suspend fun snapshotAndDeleteStudent(student: StudentEntity): Result<Unit> {
        val backupResult = backupManager().autoBackup("before-delete")
        if (backupResult.isFailure) {
            return Result.failure(
                Exception(
                    "Automatic backup failed, so nothing was changed: ${backupResult.exceptionOrNull()?.message ?: "Unknown error"}",
                    backupResult.exceptionOrNull()
                )
            )
        }
        val marks = repository.getMarksForStudentOnce(student.id)
        undoAction = {
            repository.insertStudent(student)
            if (marks.isNotEmpty()) {
                repository.saveMarks(marks)
            }
        }
        repository.deleteStudent(student)
        return Result.success(Unit)
    }

    suspend fun snapshotAndDeleteStudents(students: List<StudentEntity>): Result<Unit> {
        if (students.isEmpty()) return Result.success(Unit)
        val backupResult = backupManager().autoBackup("before-delete")
        if (backupResult.isFailure) {
            return Result.failure(
                Exception(
                    "Automatic backup failed, so nothing was changed: ${backupResult.exceptionOrNull()?.message ?: "Unknown error"}",
                    backupResult.exceptionOrNull()
                )
            )
        }
        val marks = students.flatMap { repository.getMarksForStudentOnce(it.id) }
        undoAction = {
            students.forEach { repository.insertStudent(it) }
            if (marks.isNotEmpty()) {
                repository.saveMarks(marks)
            }
        }
        students.forEach { repository.deleteStudent(it) }
        return Result.success(Unit)
    }

    suspend fun snapshotAndDeleteSubject(subject: SubjectEntity): Result<Unit> {
        val backupResult = backupManager().autoBackup("before-delete")
        if (backupResult.isFailure) {
            return Result.failure(
                Exception(
                    "Automatic backup failed, so nothing was changed: ${backupResult.exceptionOrNull()?.message ?: "Unknown error"}",
                    backupResult.exceptionOrNull()
                )
            )
        }
        val marks = repository.getMarksForSubjectOnce(subject.id)
        undoAction = {
            repository.insertSubject(subject)
            if (marks.isNotEmpty()) {
                repository.saveMarks(marks)
            }
        }
        repository.deleteSubject(subject)
        return Result.success(Unit)
    }

    fun undoLastDelete() {
        val action = undoAction ?: return
        undoAction = null
        viewModelScope.launch {
            action()
        }
    }

    private fun backupManager(): com.abutorab.marks9b.data.local.BackupManager =
        com.abutorab.marks9b.data.local.BackupManager(getApplication())

    suspend fun autoBackup(reason: String): Result<java.io.File> =
        backupManager().autoBackup(reason)

    suspend fun exportBackupToUri(
        uri: android.net.Uri,
        context: Context
    ): Result<com.abutorab.marks9b.data.local.BackupCounts> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val payload = backupManager().createBackupPayload()
                val stream = context.contentResolver.openOutputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("Could not open destination file for writing."))
                stream.use { out ->
                    out.write(payload.json.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                Result.success(payload.counts)
            } catch (e: Exception) {
                ErrorLog.log("Backup", "exportBackupToUri failed: ${e.message ?: e::class.java.simpleName}", e)
                Result.failure(Exception("Failed to save backup: ${e.message ?: "Unknown error"}", e))
            }
        }

    suspend fun readAndValidateBackupUri(
        uri: android.net.Uri,
        context: Context
    ): Result<Pair<String, com.abutorab.marks9b.data.local.BackupSummary>> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("Could not open selected file."))
                val json = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val summaryResult = backupManager().validateAndSummarize(json)
                summaryResult.map { summary -> json to summary }
            } catch (e: Exception) {
                ErrorLog.log("Backup", "readAndValidateBackupUri failed: ${e.message ?: e::class.java.simpleName}", e)
                Result.failure(Exception("Failed to read backup file: ${e.message ?: "Unknown error"}", e))
            }
        }

    suspend fun restoreBackupWithSafetyCopy(
        json: String
    ): com.abutorab.marks9b.data.local.RestoreResult =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val manager = backupManager()
            val preCheck = manager.validateAndSummarize(json)
            if (preCheck.isFailure) {
                return@withContext com.abutorab.marks9b.data.local.RestoreResult.Error(
                    preCheck.exceptionOrNull()?.message ?: "Invalid backup file."
                )
            }
            val autoBackupResult = manager.autoBackup("before-restore")
            if (autoBackupResult.isFailure) {
                val reason = autoBackupResult.exceptionOrNull()?.message ?: "Unknown error"
                return@withContext com.abutorab.marks9b.data.local.RestoreResult.Error(
                    "Automatic backup failed, so nothing was changed: $reason"
                )
            }
            manager.restoreFromJson(json)
        }

    suspend fun listAutoBackups(): List<com.abutorab.marks9b.data.local.AutoBackupInfo> =
        backupManager().listAutoBackups()

    suspend fun readAndValidateAutoBackup(
        file: java.io.File
    ): Result<Pair<String, com.abutorab.marks9b.data.local.BackupSummary>> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val manager = backupManager()
            val textResult = manager.readAutoBackup(file)
            if (textResult.isFailure) {
                return@withContext Result.failure(
                    textResult.exceptionOrNull() ?: IllegalStateException("Could not read auto-backup.")
                )
            }
            val json = textResult.getOrThrow()
            manager.validateAndSummarize(json).map { summary -> json to summary }
        }

    suspend fun copyAutoBackupToUri(
        file: java.io.File,
        uri: android.net.Uri,
        context: Context
    ): Result<Unit> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val outStream = context.contentResolver.openOutputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Could not open destination file for writing."))
            file.inputStream().use { input ->
                outStream.use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            ErrorLog.log("Backup", "copyAutoBackupToUri failed (${file.name}): ${e.message ?: e::class.java.simpleName}", e)
            Result.failure(Exception("Failed to save copy: ${e.message ?: "Unknown error"}", e))
        }
    }
}
