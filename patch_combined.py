import sys

path = "app/src/main/java/com/abutorab/marks9b/ui/screens/CombinedTabulationScreen.kt"
with open(path, "r") as f:
    content = f.read()

# Add Zoom state to CombinedTabulationScreen
target_scroll = "val horizontalScrollState = rememberScrollState()"
if "val ZOOM_LEVELS =" not in content:
    replacement_scroll = "val horizontalScrollState = rememberScrollState()\n    val ZOOM_LEVELS = listOf(1.0f, 1.05f, 1.10f, 1.15f, 1.20f, 1.30f)\n    var zoomIndex by rememberSaveable { mutableIntStateOf(0) }\n    val zoom = ZOOM_LEVELS[zoomIndex]"
    content = content.replace(target_scroll, replacement_scroll)

target_actions = "actions = { com.abutorab.marks9b.ui.components.ThemeToggleButton() },"
replacement_actions = """actions = {
                    IconButton(onClick = { if (zoomIndex > 0) zoomIndex-- }, enabled = zoomIndex > 0) {
                        Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out")
                    }
                    Text(
                        "${(zoom * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(36.dp),
                        textAlign = TextAlign.Center
                    )
                    IconButton(onClick = { if (zoomIndex < ZOOM_LEVELS.lastIndex) zoomIndex++ }, enabled = zoomIndex < ZOOM_LEVELS.lastIndex) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in")
                    }
                    com.abutorab.marks9b.ui.components.ThemeToggleButton()
                },"""
content = content.replace(target_actions, replacement_actions)

content = content.replace("HeaderCell(\"Total\", 64.dp)", "HeaderCell(\"Total\", 64.dp, zoom = zoom)\n                        HeaderCell(\"Failed\", 52.dp, zoom = zoom)")
content = content.replace("HeaderCell(\"GPA\", 56.dp)", "HeaderCell(\"GPA\", 56.dp, zoom = zoom)")
content = content.replace("HeaderCell(\"Grade\", 56.dp)", "HeaderCell(\"Grade\", 56.dp, zoom = zoom)")
content = content.replace("HeaderCell(\"Rank\", 48.dp)", "HeaderCell(\"Rank\", 48.dp, zoom = zoom)")

# Data cells for merged view
content = content.replace("DataCell(formatDouble(result.grandTotal), 64.dp, fontWeight = FontWeight.Bold)", "DataCell(formatDouble(result.grandTotal), 64.dp, fontWeight = FontWeight.Bold, zoom = zoom)\n                                        DataCell(if (result.failedCount > 0) result.failedCount.toString() else \"-\", 52.dp, color = if (result.failedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface, localize = false, zoom = zoom)")
content = content.replace("DataCell(result.gpa?.let { \"%.2f\".format(it) } ?: \"-\", 56.dp, color = MaterialTheme.colorScheme.tertiary)", "DataCell(result.gpa?.let { \"%.2f\".format(it) } ?: \"-\", 56.dp, color = MaterialTheme.colorScheme.tertiary, zoom = zoom, localize = false)")
content = content.replace("result.letterGrade.ifEmpty { \"-\" }, 56.dp,\n                                            color = if (result.letterGrade == \"F\") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,\n                                            fontWeight = FontWeight.Bold", "result.letterGrade.ifEmpty { \"-\" }, 56.dp,\n                                            color = if (result.letterGrade == \"F\") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,\n                                            fontWeight = FontWeight.Bold,\n                                            zoom = zoom,\n                                            localize = false")
content = content.replace("DataCell(result.position?.toString() ?: \"-\", 48.dp)", "DataCell(result.position?.toString() ?: \"-\", 48.dp, zoom = zoom, localize = false)")

# Data cells for un-merged view empty row
content = content.replace("DataCell(\"-\", 64.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))", "DataCell(\"-\", 64.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), zoom = zoom)\n                                        DataCell(\"-\", 52.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), zoom = zoom)")
content = content.replace("DataCell(\"-\", 56.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))", "DataCell(\"-\", 56.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), zoom = zoom)")
content = content.replace("DataCell(\"-\", 48.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))", "DataCell(\"-\", 48.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), zoom = zoom)")

# Need to fix the data cells in the un-merged view (the mid/ann part below)
with open(path, "w") as f:
    f.write(content)
print("Updated")
