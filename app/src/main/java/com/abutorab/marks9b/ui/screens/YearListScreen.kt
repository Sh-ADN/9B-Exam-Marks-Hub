package com.abutorab.marks9b.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.abutorab.marks9b.data.local.entity.SubjectCatalog
import com.abutorab.marks9b.data.local.entity.YearEntity
import com.abutorab.marks9b.data.remote.SheetsSyncService
import com.abutorab.marks9b.ui.MarksViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private sealed interface SheetCheckConfirm {
    val sheetId: String

    data class Verified(
        override val sheetId: String,
        val info: SheetsSyncService.SheetInfo
    ) : SheetCheckConfirm

    data class Failed(
        override val sheetId: String,
        val errorMessage: String
    ) : SheetCheckConfirm
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun YearListScreen(
    viewModel: MarksViewModel,
    onNavigateToTerms: (Int) -> Unit
) {
    val yearsFlow = remember { viewModel.getAllYears() }
    val years by yearsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var showAddDialog by remember { mutableStateOf(false) }
    var yearToEdit by remember { mutableStateOf<YearEntity?>(null) }
    var yearIdPendingUnsyncPrompt by remember { mutableStateOf<Int?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Years") },
                actions = { com.abutorab.marks9b.ui.components.ThemeToggleButton() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add Year")
            }
        }
    ) { innerPadding ->
        if (years.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.DateRange,
                        contentDescription = "No years",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "No years yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Tap + to add your first year",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(years, key = { it.id }) { year ->
                    SwipeToDeleteContainer(
                        item = year,
                        confirmTitle = "Delete year?",
                        confirmMessage = "Delete '${year.label}' with all its terms, students and marks? You can tap Undo right after.",
                        onDelete = {
                            coroutineScope.launch {
                                val deleteResult = viewModel.snapshotAndDeleteYear(it)
                                if (deleteResult.isFailure) {
                                    snackbarHostState.showSnackbar(
                                        deleteResult.exceptionOrNull()?.message
                                            ?: "Automatic backup failed, so nothing was changed: Unknown error"
                                    )
                                    return@launch
                                }
                                val result = snackbarHostState.showSnackbar("Year deleted", "Undo", duration = SnackbarDuration.Long)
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
                                    onClick = { onNavigateToTerms(year.id) },
                                    onLongClick = { yearToEdit = year }
                                )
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
                                    Icon(
                                        imageVector = Icons.Default.DateRange,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Text(
                                    text = year.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showAddDialog) {
            YearDialog(
                existingYear = null,
                viewModel = viewModel,
                onDismiss = { showAddDialog = false },
                onSaved = { showAddDialog = false }
            )
        }

        val editingYear = yearToEdit
        if (editingYear != null) {
            YearDialog(
                existingYear = editingYear,
                viewModel = viewModel,
                onDismiss = { yearToEdit = null },
                onSaved = { promptUnsync ->
                    yearToEdit = null
                    if (promptUnsync) {
                        yearIdPendingUnsyncPrompt = editingYear.id
                    }
                }
            )
        }

        val pendingUnsyncYearId = yearIdPendingUnsyncPrompt
        if (pendingUnsyncYearId != null) {
            AlertDialog(
                onDismissRequest = { yearIdPendingUnsyncPrompt = null },
                title = { Text("Mark year as not exported?") },
                text = {
                    Text("Mark all marks in this year as NOT exported, so they are sent to the new sheet?")
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.markYearAsUnsynced(pendingUnsyncYearId)
                            yearIdPendingUnsyncPrompt = null
                        },
                        modifier = Modifier.testTag("unsync_year_confirm_button")
                    ) {
                        Text("Yes, mark as not exported")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { yearIdPendingUnsyncPrompt = null },
                        modifier = Modifier.testTag("unsync_year_keep_button")
                    ) {
                        Text("No, keep as is")
                    }
                }
            )
        }
    }
}

@Composable
private fun YearDialog(
    existingYear: YearEntity?,
    viewModel: MarksViewModel,
    onDismiss: () -> Unit,
    onSaved: (promptUnsync: Boolean) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var label by remember(existingYear?.id) { mutableStateOf(existingYear?.label ?: "") }
    var sheetUrl by remember(existingYear?.id) {
        mutableStateOf(existingYear?.sheetId?.let { "https://docs.google.com/spreadsheets/d/$it/edit" } ?: "")
    }
    var sheetUrlError by remember(existingYear?.id) { mutableStateOf<String?>(null) }
    var isChecking by remember(existingYear?.id) { mutableStateOf(false) }
    var confirmState by remember(existingYear?.id) { mutableStateOf<SheetCheckConfirm?>(null) }

    fun commitSave(confirmedSheetId: String?) {
        if (existingYear == null) {
            viewModel.insertYear(label, confirmedSheetId)
            onSaved(false)
        } else {
            coroutineScope.launch {
                val switchedFromDifferentSheet = existingYear.sheetId != null &&
                    confirmedSheetId != null &&
                    confirmedSheetId != existingYear.sheetId
                val hasMarks = if (switchedFromDifferentSheet) {
                    val terms = viewModel.getTermsForYear(existingYear.id).first()
                    terms.any { term ->
                        viewModel.getMarksForTerm(term.id).first().isNotEmpty()
                    }
                } else {
                    false
                }
                viewModel.updateYear(existingYear.copy(label = label, sheetId = confirmedSheetId))
                onSaved(switchedFromDifferentSheet && hasMarks)
            }
        }
    }

    val currentConfirm = confirmState
    if (currentConfirm != null) {
        when (currentConfirm) {
            is SheetCheckConfirm.Verified -> {
                val expectedSubjectTabs = remember { SubjectCatalog.subjects.map { it.sheetTabName } }
                val actualTabs = remember(currentConfirm.info.tabs) { currentConfirm.info.tabs.toSet() }
                val foundSubjectCount = expectedSubjectTabs.count { it in actualTabs }
                val hasTabulation = "Tabulation_Sheet" in actualTabs
                val allExpectedTabs = remember { expectedSubjectTabs + "Tabulation_Sheet" }
                val missingTabs = remember(actualTabs) { allExpectedTabs.filter { it !in actualTabs } }
                val noneFound = foundSubjectCount == 0 && !hasTabulation

                AlertDialog(
                    onDismissRequest = { confirmState = null },
                    title = { Text("Link this year to '${currentConfirm.info.title}'?") },
                    text = {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Subject tabs found: $foundSubjectCount of ${expectedSubjectTabs.size}")
                            Text("Tabulation_Sheet: ${if (hasTabulation) "found" else "missing"}")
                            if (missingTabs.isNotEmpty()) {
                                val listed = missingTabs.take(8).joinToString(", ")
                                val extra = if (missingTabs.size > 8) " …and ${missingTabs.size - 8} more" else ""
                                Text(
                                    text = "Missing tabs: $listed$extra",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (noneFound) {
                                Text(
                                    text = "This doesn't look like a marks sheet.",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    },
                    confirmButton = {
                        if (!noneFound) {
                            TextButton(
                                onClick = {
                                    val targetId = currentConfirm.sheetId
                                    confirmState = null
                                    commitSave(targetId)
                                },
                                modifier = Modifier.testTag("confirm_link_sheet_button")
                            ) {
                                Text("Link")
                            }
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { confirmState = null },
                            modifier = Modifier.testTag("cancel_link_sheet_button")
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            }

            is SheetCheckConfirm.Failed -> {
                AlertDialog(
                    onDismissRequest = { confirmState = null },
                    title = { Text("Could not check Google Sheet") },
                    text = {
                        Text(currentConfirm.errorMessage)
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val targetId = currentConfirm.sheetId
                                confirmState = null
                                commitSave(targetId)
                            },
                            modifier = Modifier.testTag("save_sheet_anyway_button")
                        ) {
                            Text("Save anyway")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { confirmState = null },
                            modifier = Modifier.testTag("cancel_failed_sheet_button")
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            }
        }
        return
    }

    AlertDialog(
        onDismissRequest = { if (!isChecking) onDismiss() },
        title = { Text(if (existingYear == null) "Add Year" else "Edit Year") },
        text = {
            Column {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    enabled = !isChecking,
                    label = { Text(if (existingYear == null) "Year (e.g. 2026)" else "Year") },
                    modifier = Modifier.fillMaxWidth().testTag("year_label_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = sheetUrl,
                    onValueChange = {
                        sheetUrl = it
                        sheetUrlError = null
                    },
                    enabled = !isChecking,
                    isError = sheetUrlError != null,
                    supportingText = sheetUrlError?.let { errorMsg ->
                        { Text(errorMsg) }
                    },
                    label = { Text("Google Sheet URL (optional)") },
                    modifier = Modifier.fillMaxWidth().testTag("year_sheet_url_input")
                )
                if (isChecking) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Checking Google Sheet...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isChecking,
                onClick = {
                    if (label.isNotBlank()) {
                        if (sheetUrl.isBlank()) {
                            commitSave(null)
                        } else {
                            val extractedId = extractSheetId(sheetUrl)
                            if (extractedId == null) {
                                sheetUrlError = "This doesn't look like a Google Sheets link"
                            } else if (extractedId == existingYear?.sheetId) {
                                commitSave(extractedId)
                            } else {
                                isChecking = true
                                coroutineScope.launch {
                                    val checkResult = SheetsSyncService.checkSheet(extractedId)
                                    isChecking = false
                                    confirmState = if (checkResult.isSuccess) {
                                        SheetCheckConfirm.Verified(extractedId, checkResult.getOrThrow())
                                    } else {
                                        SheetCheckConfirm.Failed(
                                            extractedId,
                                            checkResult.exceptionOrNull()?.message ?: "Could not reach Google Sheet."
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("year_save_button")
            ) {
                Text(if (existingYear == null) "Add" else "Save")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isChecking,
                onClick = onDismiss,
                modifier = Modifier.testTag("year_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

private val SHEET_ID_REGEX = Regex("^[A-Za-z0-9_-]{20,}$")
private val SHEET_URL_REGEX = Regex("/spreadsheets/d/([A-Za-z0-9_-]{20,})(?:[/?#]|$)")

fun extractSheetId(url: String): String? {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return null
    if (SHEET_ID_REGEX.matches(trimmed)) return trimmed
    return SHEET_URL_REGEX.find(trimmed)?.groupValues?.get(1)
}
