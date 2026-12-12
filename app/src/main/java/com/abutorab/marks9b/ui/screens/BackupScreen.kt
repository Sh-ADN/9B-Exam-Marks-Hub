package com.abutorab.marks9b.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abutorab.marks9b.data.local.AutoBackupInfo
import com.abutorab.marks9b.data.local.BackupManager
import com.abutorab.marks9b.data.local.BackupSummary
import com.abutorab.marks9b.data.local.ErrorLog
import com.abutorab.marks9b.data.local.MarksDatabase
import com.abutorab.marks9b.data.local.RestoreResult
import com.abutorab.marks9b.ui.MarksViewModel
import com.abutorab.marks9b.ui.components.ThemeToggleButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class PendingRestoreConfirmation(
    val json: String,
    val summary: BackupSummary
)

private data class EmergencyCopyFolder(
    val folderName: String,
    val displayDate: String,
    val files: List<File>,
    val sortTimestampMillis: Long
)

private val EMERGENCY_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

private suspend fun loadEmergencyCopies(context: android.content.Context): List<EmergencyCopyFolder> =
    withContext(Dispatchers.IO) {
        val safetyDir = File(context.filesDir, "db_safety")
        if (!safetyDir.exists() || !safetyDir.isDirectory) return@withContext emptyList()
        val folders = safetyDir.listFiles { file -> file.isDirectory } ?: return@withContext emptyList()
        folders.mapNotNull { dir ->
            val files = dir.listFiles { file -> file.isFile }
                ?.sortedWith(
                    compareBy<File> {
                        when (it.name) {
                            "marks_database" -> 0
                            "marks_database-wal" -> 1
                            "marks_database-shm" -> 2
                            else -> 3
                        }
                    }.thenBy { it.name }
                ) ?: emptyList()
            if (files.isEmpty()) return@mapNotNull null
            val displayDate = LocalDateTime.ofInstant(
                Instant.ofEpochMilli(dir.lastModified()),
                ZoneId.systemDefault()
            ).format(EMERGENCY_DATE_FORMATTER)
            EmergencyCopyFolder(
                folderName = dir.name,
                displayDate = displayDate,
                files = files,
                sortTimestampMillis = dir.lastModified()
            )
        }.sortedWith(
            compareByDescending<EmergencyCopyFolder> { it.sortTimestampMillis }
                .thenByDescending { it.folderName.removePrefix("v").toIntOrNull() ?: Int.MIN_VALUE }
        )
    }

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${(bytes + 512L) / 1024L} KB"
        else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    viewModel: MarksViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var isBusy by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf<String?>(null) }
    var autoBackups by remember { mutableStateOf<List<AutoBackupInfo>>(emptyList()) }
    var emergencyCopies by remember { mutableStateOf<List<EmergencyCopyFolder>>(emptyList()) }
    var lastSafetyCopyError by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<PendingRestoreConfirmation?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingCopySourceFile by remember { mutableStateOf<File?>(null) }
    var pendingEmergencyFile by remember { mutableStateOf<File?>(null) }
    var errorLogText by remember { mutableStateOf("") }
    var showClearErrorLogDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        autoBackups = viewModel.listAutoBackups()
        emergencyCopies = loadEmergencyCopies(context)
        lastSafetyCopyError = withContext(Dispatchers.IO) {
            MarksDatabase.getLastSafetyCopyError(context)
        }
        errorLogText = withContext(Dispatchers.IO) {
            ErrorLog.read()
        }
    }

    val last40ErrorLogLines = remember(errorLogText) {
        if (errorLogText.isBlank()) ""
        else {
            val rawLines = errorLogText.lines()
            val trimmed = if (rawLines.isNotEmpty() && rawLines.last().isEmpty()) rawLines.dropLast(1) else rawLines
            trimmed.takeLast(40).joinToString("\n")
        }
    }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isBusy = true
            busyLabel = "Saving backup..."
            try {
                val result = viewModel.exportBackupToUri(uri, context)
                result.onSuccess { counts ->
                    snackbarHostState.showSnackbar(
                        message = "Backup saved: ${counts.students} students, ${counts.marks} marks",
                        duration = SnackbarDuration.Long
                    )
                }.onFailure { err ->
                    errorMessage = err.message ?: "Failed to save backup."
                }
            } finally {
                isBusy = false
                busyLabel = null
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isBusy = true
            busyLabel = "Reading and checking backup file..."
            try {
                val result = viewModel.readAndValidateBackupUri(uri, context)
                result.onSuccess { (json, summary) ->
                    pendingRestore = PendingRestoreConfirmation(json = json, summary = summary)
                }.onFailure { err ->
                    errorMessage = err.message ?: "Could not use the selected backup file."
                }
            } finally {
                isBusy = false
                busyLabel = null
            }
        }
    }

    val saveAutoCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val sourceFile = pendingCopySourceFile
        pendingCopySourceFile = null
        if (uri == null || sourceFile == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isBusy = true
            busyLabel = "Saving copy..."
            try {
                val result = viewModel.copyAutoBackupToUri(sourceFile, uri, context)
                result.onSuccess {
                    snackbarHostState.showSnackbar(
                        message = "Backup copy saved.",
                        duration = SnackbarDuration.Short
                    )
                }.onFailure { err ->
                    errorMessage = err.message ?: "Failed to save backup copy."
                }
            } finally {
                isBusy = false
                busyLabel = null
            }
        }
    }

    val saveEmergencyFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val sourceFile = pendingEmergencyFile
        pendingEmergencyFile = null
        if (uri == null || sourceFile == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isBusy = true
            busyLabel = "Saving emergency copy..."
            try {
                val copyResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val outStream = context.contentResolver.openOutputStream(uri)
                            ?: throw IllegalStateException("Could not open destination file for writing.")
                        sourceFile.inputStream().use { input ->
                            outStream.use { output ->
                                input.copyTo(output)
                                output.flush()
                            }
                        }
                    }
                }
                copyResult.onSuccess {
                    snackbarHostState.showSnackbar(
                        message = "Saved copy of ${sourceFile.name}.",
                        duration = SnackbarDuration.Short
                    )
                }.onFailure { err ->
                    ErrorLog.log("Backup", "Failed to save emergency copy of ${sourceFile.name}", err)
                    errorMessage = err.message ?: "Failed to save copy of ${sourceFile.name}."
                }
            } finally {
                isBusy = false
                busyLabel = null
            }
        }
    }

    val saveErrorLogLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isBusy = true
            busyLabel = "Saving error log..."
            try {
                val saveResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val content = ErrorLog.read()
                        val outStream = context.contentResolver.openOutputStream(uri)
                            ?: throw IllegalStateException("Could not open destination file for writing.")
                        outStream.use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                            out.flush()
                        }
                    }
                }
                saveResult.onSuccess {
                    snackbarHostState.showSnackbar(
                        message = "Error log saved.",
                        duration = SnackbarDuration.Short
                    )
                }.onFailure { err ->
                    ErrorLog.log("Backup", "Failed to save error log copy: ${err.message ?: err::class.java.simpleName}", err)
                    errorLogText = withContext(Dispatchers.IO) { ErrorLog.read() }
                    errorMessage = err.message ?: "Failed to save error log."
                }
            } finally {
                isBusy = false
                busyLabel = null
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Backup & Restore") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("backup_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = { ThemeToggleButton() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
            ) {
                if (isBusy) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_progress_indicator")
                    )
                    if (!busyLabel.isNullOrBlank()) {
                        Text(
                            text = busyLabel!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Manual Backup & Restore",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Save all years, terms, students, subjects, and marks to a file on your device, or restore from a saved backup.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Button(
                                    onClick = {
                                        saveBackupLauncher.launch(BackupManager.suggestedBackupFileName())
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("save_backup_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Save,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Save backup to a file")
                                }

                                OutlinedButton(
                                    onClick = {
                                        openBackupLauncher.launch(
                                            arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")
                                        )
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("restore_from_file_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.UploadFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Restore from a file")
                                }
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Automatic backups on this phone",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Text(
                                text = "A safety copy of your data is saved here automatically before any restore.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (autoBackups.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No automatic backups yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        itemsIndexed(autoBackups, key = { _, item -> item.fileName }) { index, entry ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auto_backup_card_$index")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = entry.reason,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = entry.displayDate,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = entry.fileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    isBusy = true
                                                    busyLabel = "Checking automatic backup..."
                                                    try {
                                                        val result = viewModel.readAndValidateAutoBackup(entry.file)
                                                        result.onSuccess { (json, summary) ->
                                                            pendingRestore = PendingRestoreConfirmation(
                                                                json = json,
                                                                summary = summary
                                                            )
                                                        }.onFailure { err ->
                                                            errorMessage = err.message
                                                                ?: "Could not read automatic backup."
                                                        }
                                                    } finally {
                                                        isBusy = false
                                                        busyLabel = null
                                                    }
                                                }
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("restore_auto_backup_$index")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Restore,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Restore")
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                pendingCopySourceFile = entry.file
                                                saveAutoCopyLauncher.launch(entry.fileName)
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("save_auto_backup_copy_$index")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Save a copy")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Emergency copies (from app updates)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Text(
                                text = "Raw database files saved automatically before the database opens after an app update.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!lastSafetyCopyError.isNullOrBlank()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Last emergency copy error: $lastSafetyCopyError",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }

                    if (emergencyCopies.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No emergency copies yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        itemsIndexed(emergencyCopies, key = { _, item -> "emergency_${item.folderName}" }) { folderIndex, folderEntry ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("emergency_copy_folder_$folderIndex")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Version ${folderEntry.folderName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = folderEntry.displayDate,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    folderEntry.files.forEachIndexed { fileIndex, file ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = file.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = formatFileSize(file.length()),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    pendingEmergencyFile = file
                                                    saveEmergencyFileLauncher.launch("${folderEntry.folderName}-${file.name}")
                                                },
                                                enabled = !isBusy,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("save_emergency_copy_${folderIndex}_$fileIndex")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Download,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Save a copy")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BugReport,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Error log",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }

                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (last40ErrorLogLines.isEmpty()) {
                                    Text(
                                        text = "No errors recorded",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    SelectionContainer {
                                        Text(
                                            text = last40ErrorLogLines,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val fileName = "MarksHub-errors-${LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)}.txt"
                                            saveErrorLogLauncher.launch(fileName)
                                        },
                                        enabled = !isBusy && last40ErrorLogLines.isNotEmpty(),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("save_error_log_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Save a copy")
                                    }
                                    OutlinedButton(
                                        onClick = { showClearErrorLogDialog = true },
                                        enabled = !isBusy && last40ErrorLogLines.isNotEmpty(),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("clear_error_log_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Clear")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val currentPending = pendingRestore
    if (currentPending != null) {
        val summary = currentPending.summary
        val c = summary.counts
        AlertDialog(
            onDismissRequest = {
                if (!isBusy) pendingRestore = null
            },
            title = { Text("Restore backup?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Date: ${summary.formattedCreatedAt}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Contains: ${c.years} years, ${c.terms} terms, ${c.students} students, ${c.subjects} subjects, ${c.marks} marks",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "This REPLACES all data on this phone with the backup. A backup of the current data is saved automatically first.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toRestore = currentPending.json
                        pendingRestore = null
                        coroutineScope.launch {
                            isBusy = true
                            busyLabel = "Saving automatic backup and restoring data..."
                            try {
                                when (val res = viewModel.restoreBackupWithSafetyCopy(toRestore)) {
                                    is RestoreResult.Success -> {
                                        autoBackups = viewModel.listAutoBackups()
                                        snackbarHostState.showSnackbar(
                                            message = "Restored ${res.counts.students} students and ${res.counts.marks} marks.",
                                            duration = SnackbarDuration.Long
                                        )
                                    }
                                    is RestoreResult.Error -> {
                                        autoBackups = viewModel.listAutoBackups()
                                        errorMessage = res.message
                                    }
                                }
                            } finally {
                                isBusy = false
                                busyLabel = null
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_restore_button")
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingRestore = null },
                    modifier = Modifier.testTag("cancel_restore_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    val currentError = errorMessage
    if (currentError != null) {
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text("Backup & Restore Error") },
            text = { Text(currentError) },
            confirmButton = {
                TextButton(
                    onClick = { errorMessage = null },
                    modifier = Modifier.testTag("dismiss_backup_error_button")
                ) {
                    Text("OK")
                }
            }
        )
    }

    if (showClearErrorLogDialog) {
        AlertDialog(
            onDismissRequest = { showClearErrorLogDialog = false },
            title = { Text("Clear error log?") },
            text = { Text("This deletes all recorded error and crash messages on this phone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearErrorLogDialog = false
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) { ErrorLog.clear() }
                            errorLogText = ""
                            snackbarHostState.showSnackbar(
                                message = "Error log cleared.",
                                duration = SnackbarDuration.Short
                            )
                        }
                    },
                    modifier = Modifier.testTag("confirm_clear_error_log_button")
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearErrorLogDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
