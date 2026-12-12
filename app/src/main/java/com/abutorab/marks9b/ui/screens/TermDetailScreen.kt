package com.abutorab.marks9b.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.abutorab.marks9b.data.local.PreferencesHelper
import com.abutorab.marks9b.data.local.entity.*
import com.abutorab.marks9b.data.remote.InvalidRosterEntry
import com.abutorab.marks9b.data.remote.SheetsSyncService
import com.abutorab.marks9b.data.remote.RosterSync
import com.abutorab.marks9b.data.remote.SubjectChangingUpdate
import com.abutorab.marks9b.ui.MarksViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TermDetailScreen(
    termId: Int,
    viewModel: MarksViewModel,
    onNavigateToMarksEntry: (Int, Int) -> Unit,
    onNavigateToTabulation: (Int) -> Unit,
    onNavigateToDashboard: (Int) -> Unit,
    onNavigateToMarksheet: (Int) -> Unit,
    onNavigateToMeritList: (Int) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(termId) {
        PreferencesHelper.saveLastOpenedTerm(context, termId)
    }

    val termFlow = remember(termId) { viewModel.getTermById(termId) }
    val term by termFlow.collectAsStateWithLifecycle(initialValue = null)
    if (term == null) return
    val yearId = term!!.yearId
    val yearFlow = remember(yearId) { viewModel.getYearById(yearId) }
    val year by yearFlow.collectAsStateWithLifecycle(initialValue = null)
    
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Students", "Subjects", "Marks")
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val result = viewModel.importStudentsFromCsv(yearId, uri, context)
                val message = result.errorMessage
                    ?: "CSV import: ${result.added} added, ${result.skippedDuplicate} skipped (roll already exists), ${result.skippedInvalid} skipped (invalid)"
                snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Long)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(term!!.label) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    actions = {
                        com.abutorab.marks9b.ui.components.ThemeToggleButton()
                        IconButton(onClick = { onNavigateToDashboard(termId) }) {
                            Icon(Icons.Default.Dashboard, contentDescription = "View Dashboard")
                        }
                        IconButton(onClick = { onNavigateToTabulation(termId) }) {
                            Icon(Icons.Default.TableChart, contentDescription = "View Tabulation")
                        }
                        IconButton(onClick = { onNavigateToMeritList(termId) }) {
                            Icon(Icons.Default.Leaderboard, contentDescription = "View Merit List")
                        }
                        if (selectedTabIndex == 0 && year?.sheetId == null) {
                            var showMenu by remember { mutableStateOf(false) }
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More options")
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Import CSV") },
                                    onClick = {
                                        showMenu = false
                                        launcher.launch("*/*")
                                    }
                                )
                            }
                        }
                    }
                )
                TabRow(selectedTabIndex = selectedTabIndex) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = { selectedTabIndex = index },
                            text = { Text(title) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            if (selectedTabIndex == 0) {
                StudentsTab(
                    yearId = yearId,
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    coroutineScope = coroutineScope,
                    onNavigateToMarksheet = onNavigateToMarksheet
                )
            } else if (selectedTabIndex == 1) {
                SubjectsTab(termId = termId, viewModel = viewModel)
            } else {
                MarksTab(termId = termId, viewModel = viewModel, onNavigateToMarksEntry = onNavigateToMarksEntry)
            }
        }
    }
}

private data class PendingSubjectSyncState(
    val subjectUpdates: List<SubjectChangingUpdate>,
    val addedCount: Int,
    val nameOnlyCount: Int,
    val subjectWithNameChangeCount: Int,
    val invalidCount: Int,
    val missingToConfirm: List<StudentEntity>,
    val tooManyMissing: Boolean,
    val missingCount: Int
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StudentsTab(
    yearId: Int,
    viewModel: MarksViewModel,
    snackbarHostState: SnackbarHostState,
    coroutineScope: kotlinx.coroutines.CoroutineScope,
    onNavigateToMarksheet: (Int) -> Unit
) {
    val yearFlow = remember(yearId) { viewModel.getYearById(yearId) }
    val year by yearFlow.collectAsStateWithLifecycle(initialValue = null)
    val studentsFlow = remember(yearId) { viewModel.getStudentsForYear(yearId) }
    val students by studentsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var showAddSheet by remember { mutableStateOf(false) }
    var studentToEdit by remember { mutableStateOf<StudentEntity?>(null) }
    var isSyncing by remember { mutableStateOf(false) }
    var pendingDeletions by remember { mutableStateOf<List<StudentEntity>>(emptyList()) }
    var invalidEntries by remember { mutableStateOf<List<InvalidRosterEntry>>(emptyList()) }
    var pendingSubjectSync by remember { mutableStateOf<PendingSubjectSyncState?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val hasSheet = year?.sheetId != null

    val filteredStudents = remember(students, searchQuery) {
        if (searchQuery.isBlank()) students
        else students.filter {
            it.name.contains(searchQuery, ignoreCase = true) || it.roll.toString().contains(searchQuery)
        }
    }

    fun finishSubjectSync(applyChanges: Boolean) {
        val pending = pendingSubjectSync ?: return
        pendingSubjectSync = null

        val updatedCount = if (applyChanges) {
            pending.subjectUpdates.forEach { change ->
                viewModel.updateStudent(
                    change.local.copy(
                        name = change.normalizedEntry.name,
                        religion = change.normalizedEntry.religion,
                        group = change.normalizedEntry.group,
                        optionalType = change.normalizedEntry.optionalType
                    )
                )
            }
            pending.nameOnlyCount + pending.subjectUpdates.size
        } else {
            pending.nameOnlyCount + pending.subjectWithNameChangeCount
        }

        if (pending.tooManyMissing) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    "${pending.missingCount} students on this phone are missing from the sheet — too many to be safe, so nobody was deleted. Check Tabulation_Sheet."
                )
            }
        } else {
            if (pending.missingToConfirm.isNotEmpty()) {
                pendingDeletions = pending.missingToConfirm
            }
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    "Synced: ${pending.addedCount} added, $updatedCount updated, ${pending.invalidCount} invalid (not applied)"
                )
            }
        }
    }

    fun runSync() {
        val sheetId = year?.sheetId ?: return
        isSyncing = true
        coroutineScope.launch {
            val result = SheetsSyncService.fetchRoster(sheetId)
            if (result.isSuccess) {
                val roster = result.getOrNull() ?: emptyList()
                if (roster.isEmpty()) {
                    isSyncing = false
                    snackbarHostState.showSnackbar(
                        "The sheet returned no students. Nothing was changed — check Tabulation_Sheet."
                    )
                    return@launch
                }

                val diff = RosterSync.diff(students, roster)
                if (diff.invalidRowCount * 2 > roster.size) {
                    isSyncing = false
                    snackbarHostState.showSnackbar(
                        "Most roster rows have invalid codes — the Tabulation_Sheet columns may have moved. Nothing was changed."
                    )
                    return@launch
                }

                val tooManyMissing = diff.missingLocally.size > maxOf(3, students.size / 10)
                val willDelete = !tooManyMissing && diff.missingLocally.isNotEmpty()
                val willChangeSomething = diff.toInsert.isNotEmpty() || diff.toUpdate.isNotEmpty() || willDelete

                if (willChangeSomething) {
                    val backupResult = viewModel.autoBackup("before-roster-sync")
                    if (backupResult.isFailure) {
                        isSyncing = false
                        snackbarHostState.showSnackbar(
                            "Automatic backup failed, so nothing was changed: ${backupResult.exceptionOrNull()?.message ?: "Unknown error"}"
                        )
                        return@launch
                    }
                }
                isSyncing = false

                invalidEntries = diff.invalidEntries

                diff.toInsert.forEach { entry ->
                    viewModel.insertStudent(
                        StudentEntity(
                            yearId = yearId,
                            roll = entry.roll,
                            name = entry.name,
                            religion = entry.religion,
                            group = entry.group,
                            optionalType = entry.optionalType
                        )
                    )
                }

                diff.nameOnlyUpdates.forEach { (local, entry) ->
                    viewModel.updateStudent(local.copy(name = entry.name))
                }

                diff.subjectChangingUpdates.forEach { change ->
                    if (change.nameChanged) {
                        viewModel.updateStudent(change.local.copy(name = change.normalizedEntry.name))
                    }
                }

                val addedCount = diff.toInsert.size
                val nameOnlyCount = diff.nameOnlyUpdates.size
                val subjectWithNameChangeCount = diff.subjectChangingUpdates.count { it.nameChanged }
                val invalidCount = diff.invalidRowCount

                if (diff.subjectChangingUpdates.isNotEmpty()) {
                    pendingSubjectSync = PendingSubjectSyncState(
                        subjectUpdates = diff.subjectChangingUpdates,
                        addedCount = addedCount,
                        nameOnlyCount = nameOnlyCount,
                        subjectWithNameChangeCount = subjectWithNameChangeCount,
                        invalidCount = invalidCount,
                        missingToConfirm = if (!tooManyMissing) diff.missingLocally else emptyList(),
                        tooManyMissing = tooManyMissing,
                        missingCount = diff.missingLocally.size
                    )
                } else if (tooManyMissing) {
                    snackbarHostState.showSnackbar(
                        "${diff.missingLocally.size} students on this phone are missing from the sheet — too many to be safe, so nobody was deleted. Check Tabulation_Sheet."
                    )
                } else {
                    if (diff.missingLocally.isNotEmpty()) {
                        pendingDeletions = diff.missingLocally
                    }
                    snackbarHostState.showSnackbar(
                        "Synced: $addedCount added, $nameOnlyCount updated, $invalidCount invalid (not applied)"
                    )
                }
            } else {
                isSyncing = false
                snackbarHostState.showSnackbar(result.exceptionOrNull()?.message ?: "Sync failed")
            }
        }
    }

    val duplicateRollGroups = remember(students) {
        students.groupBy { it.roll }
            .filterValues { it.size > 1 }
            .toSortedMap()
    }
    val oversizedRollStudents = remember(students) {
        students.filter { it.roll > MAX_REASONABLE_ROLL }.sortedBy { it.roll }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (duplicateRollGroups.isNotEmpty()) {
            val details = duplicateRollGroups.entries.joinToString(", ") { (roll, list) ->
                "$roll (${list.size} students)"
            }
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Duplicate roll numbers: $details. Long-press one to change its roll, or swipe to delete it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        if (oversizedRollStudents.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    oversizedRollStudents.forEach { student ->
                        Text(
                            text = "Roll ${student.roll} (${student.name}) is above $MAX_REASONABLE_ROLL — tabulation screens will be very long.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
        if (students.isNotEmpty()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by name or roll") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (students.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "No students",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "No students yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (hasSheet) "Tap sync to pull students from the linked Sheet" else "Import a CSV or tap + to add one",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            } else if (filteredStudents.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "No matches",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "No matches",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Try a different name or roll number",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 80.dp)
                ) {
                    if (invalidEntries.isNotEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        "Skipped ${invalidEntries.size} invalid/incomplete row(s) from the Sheet:",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    invalidEntries.forEach { invalid ->
                                        Text(
                                            invalid.formatMessage(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                    items(filteredStudents, key = { it.id }) { student ->
                        SwipeToDeleteContainer(
                            item = student,
                            confirmTitle = "Delete student?",
                            confirmMessage = "Delete ${student.name} (Roll ${student.roll})?",
                            onDelete = { 
                                coroutineScope.launch {
                                    val deleteResult = viewModel.snapshotAndDeleteStudent(it)
                                    if (deleteResult.isFailure) {
                                        snackbarHostState.showSnackbar(
                                            deleteResult.exceptionOrNull()?.message
                                                ?: "Automatic backup failed, so nothing was changed: Unknown error"
                                        )
                                        return@launch
                                    }
                                    val result = snackbarHostState.showSnackbar("Student deleted", "Undo", duration = SnackbarDuration.Long)
                                    if (result == SnackbarResult.ActionPerformed) {
                                        viewModel.undoLastDelete()
                                    }
                                }
                            }
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = { onNavigateToMarksheet(student.id) },
                                        onLongClick = { studentToEdit = student }
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(MaterialTheme.colorScheme.primaryContainer, androidx.compose.foundation.shape.CircleShape),
                                        contentAlignment = androidx.compose.ui.Alignment.Center
                                    ) {
                                        Text(
                                            text = student.roll.toString(),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column {
                                        Text(
                                            text = student.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)) {
                                                Text(text = "Roll ${student.roll}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
                                            }
                                            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)) {
                                                Text(text = student.group, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
                                            }
                                            if (student.religion.isNotBlank()) {
                                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)) {
                                                    Text(text = student.religion, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = { if (hasSheet) runSync() else showAddSheet = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                } else if (hasSheet) {
                    Icon(Icons.Default.Refresh, contentDescription = "Sync Roster")
                } else {
                    Icon(Icons.Default.Add, contentDescription = "Add Student")
                }
            }
        }
    }

    if (showAddSheet) {
        ModalBottomSheet(onDismissRequest = { showAddSheet = false }) {
            StudentForm(
                yearId = yearId,
                existingStudents = students,
                initialStudent = null,
                onSubmit = { student ->
                    viewModel.insertStudent(student)
                    showAddSheet = false
                }
            )
        }
    }

    if (studentToEdit != null) {
        ModalBottomSheet(onDismissRequest = { studentToEdit = null }) {
            StudentForm(
                yearId = yearId,
                existingStudents = students,
                initialStudent = studentToEdit,
                onSubmit = { student ->
                    viewModel.updateStudent(student)
                    studentToEdit = null
                }
            )
        }
    }

    if (pendingDeletions.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeletions = emptyList() },
            title = { Text("Students not found in Sheet") },
            text = {
                Column {
                    Text(
                        "These ${pendingDeletions.size} student(s) exist locally but weren't found in the linked Sheet. Delete them?",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    pendingDeletions.forEach { student ->
                        Text("Roll ${student.roll} — ${student.name}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val toDelete = pendingDeletions
                    pendingDeletions = emptyList()
                    coroutineScope.launch {
                        val deleteResult = viewModel.snapshotAndDeleteStudents(toDelete)
                        if (deleteResult.isFailure) {
                            snackbarHostState.showSnackbar(
                                deleteResult.exceptionOrNull()?.message
                                    ?: "Automatic backup failed, so nothing was changed: Unknown error"
                            )
                            return@launch
                        }
                        val result = snackbarHostState.showSnackbar("${toDelete.size} student(s) deleted", "Undo", duration = SnackbarDuration.Long)
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.undoLastDelete()
                        }
                    }
                }) {
                    Text("Delete Listed", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletions = emptyList() }) { Text("Keep All") }
            }
        )
    }

    val currentSubjectSync = pendingSubjectSync
    if (currentSubjectSync != null) {
        AlertDialog(
            onDismissRequest = { finishSubjectSync(applyChanges = false) },
            title = { Text("Subject-changing updates from the sheet") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    currentSubjectSync.subjectUpdates.forEach { update ->
                        Text(
                            text = update.changesDescription,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { finishSubjectSync(applyChanges = true) }) {
                    Text("Apply changes")
                }
            },
            dismissButton = {
                TextButton(onClick = { finishSubjectSync(applyChanges = false) }) {
                    Text("Skip")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SubjectsTab(termId: Int, viewModel: MarksViewModel) {
    val subjectsFlow = remember(termId) { viewModel.getSubjectsForTerm(termId) }
    val subjects by subjectsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val compulsory = subjects.filter { it.applicabilityType == com.abutorab.marks9b.data.local.entity.ApplicabilityType.ALL.name }
    val religion = subjects.filter { it.applicabilityType == com.abutorab.marks9b.data.local.entity.ApplicabilityType.RELIGION.name }
    val groupElectives = subjects.filter { it.applicabilityType == com.abutorab.marks9b.data.local.entity.ApplicabilityType.GROUP.name }
    val optional = subjects.filter { it.applicabilityType == com.abutorab.marks9b.data.local.entity.ApplicabilityType.OPTIONAL_TYPE.name }

    Box(modifier = Modifier.fillMaxSize()) {
        if (subjects.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.DateRange,
                        contentDescription = "No subjects",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "No subjects yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Subjects are added automatically when you create a term",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 80.dp)
            ) {
                if (compulsory.isNotEmpty()) {
                    item { SubjectSectionHeader("Compulsory") }
                    items(compulsory, key = { it.id }) { subject -> SubjectListRow(subject) }
                }
                if (religion.isNotEmpty()) {
                    item { SubjectSectionHeader("Religion") }
                    items(religion, key = { it.id }) { subject -> SubjectListRow(subject) }
                }
                if (groupElectives.isNotEmpty()) {
                    item { SubjectSectionHeader("Group Electives") }
                    items(groupElectives, key = { it.id }) { subject -> SubjectListRow(subject) }
                }
                if (optional.isNotEmpty()) {
                    item { SubjectSectionHeader("Optional") }
                    items(optional, key = { it.id }) { subject -> SubjectListRow(subject) }
                }
            }
        }
    }
}

@Composable
fun SubjectSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
fun SubjectListRow(subject: com.abutorab.marks9b.data.local.entity.SubjectEntity, onClick: (() -> Unit)? = null) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable { onClick() } else it }
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center
            ) {
                val icon = when (subject.applicabilityType) {
                    com.abutorab.marks9b.data.local.entity.ApplicabilityType.ALL.name -> Icons.Default.CheckCircle
                    com.abutorab.marks9b.data.local.entity.ApplicabilityType.GROUP.name -> Icons.Default.List
                    com.abutorab.marks9b.data.local.entity.ApplicabilityType.OPTIONAL_TYPE.name -> Icons.Default.AddCircle
                    com.abutorab.marks9b.data.local.entity.ApplicabilityType.RELIGION.name -> Icons.Default.Star
                    else -> Icons.Default.DateRange
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = subject.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
            ) {
                Text(
                    text = "Full Marks: ${subject.fullMarks}",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            if (onClick != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Go to marks",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun MarksTab(termId: Int, viewModel: MarksViewModel, onNavigateToMarksEntry: (Int, Int) -> Unit) {
    val subjectsFlow = remember(termId) { viewModel.getSubjectsForTerm(termId) }
    val subjects by subjectsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val compulsory = subjects.filter { it.applicabilityType == com.abutorab.marks9b.data.local.entity.ApplicabilityType.ALL.name }
    val religion = subjects.filter { it.applicabilityType == com.abutorab.marks9b.data.local.entity.ApplicabilityType.RELIGION.name }
    val groupElectives = subjects.filter { it.applicabilityType == com.abutorab.marks9b.data.local.entity.ApplicabilityType.GROUP.name }
    val optional = subjects.filter { it.applicabilityType == com.abutorab.marks9b.data.local.entity.ApplicabilityType.OPTIONAL_TYPE.name }

    Box(modifier = Modifier.fillMaxSize()) {
        if (subjects.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.DateRange,
                        contentDescription = "No subjects",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "No subjects yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Subjects are added automatically when you create a term",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 80.dp)
            ) {
                if (compulsory.isNotEmpty()) {
                    item { SubjectSectionHeader("Compulsory") }
                    items(compulsory, key = { it.id }) { subject -> 
                        SubjectListRow(subject, onClick = { onNavigateToMarksEntry(termId, subject.id) }) 
                    }
                }
                if (religion.isNotEmpty()) {
                    item { SubjectSectionHeader("Religion") }
                    items(religion, key = { it.id }) { subject -> 
                        SubjectListRow(subject, onClick = { onNavigateToMarksEntry(termId, subject.id) }) 
                    }
                }
                if (groupElectives.isNotEmpty()) {
                    item { SubjectSectionHeader("Group Electives") }
                    items(groupElectives, key = { it.id }) { subject -> 
                        SubjectListRow(subject, onClick = { onNavigateToMarksEntry(termId, subject.id) }) 
                    }
                }
                if (optional.isNotEmpty()) {
                    item { SubjectSectionHeader("Optional") }
                    items(optional, key = { it.id }) { subject -> 
                        SubjectListRow(subject, onClick = { onNavigateToMarksEntry(termId, subject.id) }) 
                    }
                }
            }
        }
    }
}

@Composable
fun StudentForm(
    yearId: Int,
    existingStudents: List<StudentEntity> = emptyList(),
    initialStudent: StudentEntity?,
    onSubmit: (StudentEntity) -> Unit
) {
    var name by remember { mutableStateOf(initialStudent?.name ?: "") }
    var roll by remember { mutableStateOf(initialStudent?.roll?.toString() ?: "") }
    var religion by remember { mutableStateOf(Religion.fromCode(initialStudent?.religion ?: Religion.ISLAM.code)) }
    var group by remember { mutableStateOf(StudentGroup.fromCode(initialStudent?.group ?: StudentGroup.SCIENCE.code)) }
    var optional by remember { mutableStateOf(OptionalType.fromCode(initialStudent?.optionalType ?: OptionalType.HIGHER_MATH.code)) }
    var pendingLargeRollStudent by remember { mutableStateOf<StudentEntity?>(null) }

    val parsedRoll = roll.trim().toIntOrNull()
    val conflictingStudent = remember(parsedRoll, existingStudents, initialStudent?.id) {
        if (parsedRoll == null || parsedRoll <= 0) null
        else existingStudents.firstOrNull {
            it.roll == parsedRoll && it.id != (initialStudent?.id ?: 0)
        }
    }

    Column(modifier = Modifier.padding(16.dp).fillMaxWidth()) {
        Text(if (initialStudent == null) "Add Student" else "Edit Student", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text("Name") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = roll, onValueChange = { roll = it },
            label = { Text("Roll") },
            isError = conflictingStudent != null,
            supportingText = if (conflictingStudent != null) {
                { Text("Roll $parsedRoll already belongs to ${conflictingStudent.name}") }
            } else null,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        Spacer(Modifier.height(8.dp))
        
        EnumDropdown(label = "Religion", selected = religion.name, options = Religion.values().map { it.name }) {
            religion = Religion.valueOf(it)
        }
        Spacer(Modifier.height(8.dp))
        EnumDropdown(label = "Group", selected = group.name, options = StudentGroup.values().map { it.name }) {
            group = StudentGroup.valueOf(it)
            optional = if (group == StudentGroup.SCIENCE) OptionalType.HIGHER_MATH else OptionalType.AGRICULTURE
        }
        Spacer(Modifier.height(8.dp))
        EnumDropdown(label = "Optional Type", selected = optional.name, options = OptionalType.values().map { it.name }) {
            optional = OptionalType.valueOf(it)
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val rollInt = roll.trim().toIntOrNull() ?: 0
                if (name.isNotBlank() && rollInt > 0 && conflictingStudent == null) {
                    val student = StudentEntity(
                        id = initialStudent?.id ?: 0,
                        yearId = yearId, roll = rollInt, name = name.trim(),
                        religion = religion.code, group = group.code, optionalType = optional.code
                    )
                    if (rollInt > MAX_REASONABLE_ROLL) {
                        pendingLargeRollStudent = student
                    } else {
                        onSubmit(student)
                    }
                }
            },
            modifier = Modifier.align(Alignment.End)
        ) {
            Text("Save")
        }
        Spacer(Modifier.height(32.dp))
    }

    val confirmLargeRoll = pendingLargeRollStudent
    if (confirmLargeRoll != null) {
        AlertDialog(
            onDismissRequest = { pendingLargeRollStudent = null },
            text = {
                Text("Roll ${confirmLargeRoll.roll} is above $MAX_REASONABLE_ROLL and will make the tabulation very long. Save anyway?")
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingLargeRollStudent = null
                    onSubmit(confirmLargeRoll)
                }) {
                    Text("Save anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingLargeRollStudent = null }) {
                    Text("Change")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnumDropdown(label: String, selected: String, options: List<String>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier.menuAnchor().fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
