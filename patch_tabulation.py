import sys

def patch_file(path, is_combined=False):
    with open(path, "r") as f:
        content = f.read()
    
    # 1. Imports
    if "import androidx.compose.ui.unit.TextUnit" not in content:
        content = content.replace("import androidx.compose.ui.unit.dp", "import androidx.compose.ui.unit.dp\nimport androidx.compose.ui.unit.TextUnit\nimport androidx.compose.ui.unit.sp")
    if "import androidx.compose.runtime.saveable.rememberSaveable" not in content:
        content = content.replace("import androidx.compose.runtime.*", "import androidx.compose.runtime.*\nimport androidx.compose.runtime.saveable.rememberSaveable")
    if "import androidx.compose.material.icons.filled.ZoomIn" not in content:
        content = content.replace("import androidx.compose.material.icons.filled.DateRange", "import androidx.compose.material.icons.filled.DateRange\nimport androidx.compose.material.icons.filled.ZoomIn\nimport androidx.compose.material.icons.filled.ZoomOut")
    
    # 2. Add Zoom state
    target_scroll = "val horizontalScrollState = rememberScrollState()"
    if "val ZOOM_LEVELS =" not in content:
        replacement_scroll = "val horizontalScrollState = rememberScrollState()\n    val ZOOM_LEVELS = listOf(1.0f, 1.05f, 1.10f, 1.15f, 1.20f, 1.30f)\n    var zoomIndex by rememberSaveable { mutableIntStateOf(0) }\n    val zoom = ZOOM_LEVELS[zoomIndex]"
        content = content.replace(target_scroll, replacement_scroll)
    
    # 3. Add Zoom UI to TopAppBar actions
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
    
    # 4. Failed Subject Summary Column
    target_summary = "val summaryColumns = remember { listOf(\"Total\" to 64.dp, \"GPA\" to 56.dp, \"Grade\" to 56.dp, \"Rank\" to 48.dp) }"
    replacement_summary = "val summaryColumns = remember { listOf(\"Total\" to 64.dp, \"Failed\" to 52.dp, \"GPA\" to 56.dp, \"Grade\" to 56.dp, \"Rank\" to 48.dp) }"
    content = content.replace(target_summary, replacement_summary)
    
    # 5. Modify HeaderCell definition
    target_header_def = "private fun HeaderCell(text: String, width: Dp, alignStart: Boolean = false) {"
    replacement_header_def = "private fun HeaderCell(text: String, width: Dp, alignStart: Boolean = false, zoom: Float = 1f) {"
    content = content.replace(target_header_def, replacement_header_def)
    
    target_header_modifier = "Box(modifier = Modifier.width(width).padding(horizontal = 3.dp)"
    replacement_header_modifier = "Box(modifier = Modifier.width(width * zoom).padding(horizontal = 3.dp)"
    content = content.replace(target_header_modifier, replacement_header_modifier)
    
    target_header_style = "style = MaterialTheme.typography.titleSmall,"
    replacement_header_style = "style = MaterialTheme.typography.titleSmall, fontSize = MaterialTheme.typography.titleSmall.fontSize * zoom,"
    # Need to only replace the first occurrence in HeaderCell. Let's do string block replace.
    
    header_cell_block = """@Composable
private fun HeaderCell(text: String, width: Dp, alignStart: Boolean = false) {
    Box(modifier = Modifier.width(width).padding(horizontal = 3.dp), contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (alignStart) TextAlign.Start else TextAlign.Center
        )
    }
}"""
    header_cell_new = """@Composable
private fun HeaderCell(text: String, width: Dp, alignStart: Boolean = false, zoom: Float = 1f) {
    Box(modifier = Modifier.width(width * zoom).padding(horizontal = 3.dp), contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontSize = MaterialTheme.typography.titleSmall.fontSize * zoom,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (alignStart) TextAlign.Start else TextAlign.Center
        )
    }
}"""
    if header_cell_block in content:
        content = content.replace(header_cell_block, header_cell_new)
    
    data_cell_block = """@Composable
private fun DataCell(text: String, width: Dp, alignStart: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurface, fontWeight: FontWeight = FontWeight.Bold, localize: Boolean = true) {
    Box(modifier = Modifier.width(width).padding(horizontal = 4.dp), contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.Center) {
        Text(
            NumeralFormat.localize(text, localize),
            style = MaterialTheme.typography.bodyLarge,            
            color = color,
            fontWeight = fontWeight,
            maxLines = 1,
            overflow = TextOverflow.Visible,
            textAlign = if (alignStart) TextAlign.Start else TextAlign.Center
        )
    }
}"""
    data_cell_new = """@Composable
private fun DataCell(text: String, width: Dp, alignStart: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurface, fontWeight: FontWeight = FontWeight.Bold, localize: Boolean = true, zoom: Float = 1f) {
    Box(modifier = Modifier.width(width * zoom).padding(horizontal = 4.dp), contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.Center) {
        Text(
            NumeralFormat.localize(text, localize),
            style = MaterialTheme.typography.bodyLarge,            
            fontSize = MaterialTheme.typography.bodyLarge.fontSize * zoom,
            color = color,
            fontWeight = fontWeight,
            maxLines = 1,
            overflow = TextOverflow.Visible,
            textAlign = if (alignStart) TextAlign.Start else TextAlign.Center
        )
    }
}"""
    if data_cell_block in content:
        content = content.replace(data_cell_block, data_cell_new)

    # 6. Pass zoom to all HeaderCell and DataCell calls
    # For header cells:
    content = content.replace("HeaderCell(\"Roll\", 44.dp)", "HeaderCell(\"Roll\", 44.dp, zoom = zoom)")
    content = content.replace("HeaderCell(\"Name\", 120.dp, alignStart = true)", "HeaderCell(\"Name\", 120.dp, alignStart = true, zoom = zoom)")
    content = content.replace("HeaderCell(slot.label, slot.width)", "HeaderCell(slot.label, slot.width, zoom = zoom)")
    content = content.replace("HeaderCell(label, width)", "HeaderCell(label, width, zoom = zoom)")
    
    # For data cells in the empty row:
    content = content.replace("DataCell(roll.toString(), 44.dp)", "DataCell(roll.toString(), 44.dp, zoom = zoom)")
    content = content.replace("DataCell(\"-\", 120.dp, alignStart = true, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))", "DataCell(\"-\", 120.dp, alignStart = true, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), zoom = zoom)")
    content = content.replace("DataCell(\"-\", slot.width, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))", "DataCell(\"-\", slot.width, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), zoom = zoom)")
    content = content.replace("DataCell(\"-\", width, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))", "DataCell(\"-\", width, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), zoom = zoom)")

    # For data cells in the filled row:
    content = content.replace("DataCell(result.student.roll.toString(), 44.dp)", "DataCell(result.student.roll.toString(), 44.dp, zoom = zoom)")
    content = content.replace("DataCell(result.student.name, 120.dp, alignStart = true)", "DataCell(result.student.name, 120.dp, alignStart = true, zoom = zoom)")
    content = content.replace("DataCell(text, slot.width, color = cellColor)", "DataCell(text, slot.width, color = cellColor, zoom = zoom)")
    content = content.replace("DataCell(result.grandTotal.toString(), 64.dp)", "DataCell(result.grandTotal.toString(), 64.dp, zoom = zoom)")
    
    # Added Failed Subjects
    content = content.replace(
        "DataCell(result.grandTotal.toString(), 64.dp, zoom = zoom)",
        """DataCell(result.grandTotal.toString(), 64.dp, zoom = zoom)
                                    DataCell(if (result.failedCount > 0) result.failedCount.toString() else "-", 52.dp, color = if (result.failedCount > 0) FailRed else MaterialTheme.colorScheme.onSurface, localize = false, zoom = zoom)"""
    )
    
    content = content.replace("DataCell(result.gpa?.let { \"%.2f\".format(it) } ?: \"-\", 56.dp, color = MaterialTheme.colorScheme.tertiary, localize = false)", "DataCell(result.gpa?.let { \"%.2f\".format(it) } ?: \"-\", 56.dp, color = MaterialTheme.colorScheme.tertiary, localize = false, zoom = zoom)")
    
    content = content.replace("""DataCell(
                                        result.letterGrade.ifEmpty { "-" },
                                        56.dp,
                                        color = if (result.letterGrade == "F") FailRed else MaterialTheme.colorScheme.onSurface,
                                        localize = false
                                    )""", """DataCell(
                                        result.letterGrade.ifEmpty { "-" },
                                        56.dp,
                                        color = if (result.letterGrade == "F") FailRed else MaterialTheme.colorScheme.onSurface,
                                        localize = false,
                                        zoom = zoom
                                    )""")
                                    
    content = content.replace("DataCell(result.position?.toString() ?: \"-\", 48.dp, localize = false)", "DataCell(result.position?.toString() ?: \"-\", 48.dp, localize = false, zoom = zoom)")

    if is_combined:
        content = content.replace("DataCell(result.grandTotal.toString(), 64.dp)", "DataCell(result.grandTotal.toString(), 64.dp, zoom = zoom)")
        content = content.replace("DataCell(if (result.failedCount > 0) result.failedCount.toString() else \"-\", 52.dp, color = if (result.failedCount > 0) FailRed else MaterialTheme.colorScheme.onSurface, localize = false, zoom = zoom)", "")
        content = content.replace(
            "DataCell(\"%.1f\".format(result.grandTotal), 64.dp, zoom = zoom)",
            """DataCell(\"%.1f\".format(result.grandTotal), 64.dp, zoom = zoom)
                                    DataCell(if (result.failedCount > 0) result.failedCount.toString() else "-", 52.dp, color = if (result.failedCount > 0) FailRed else MaterialTheme.colorScheme.onSurface, localize = false, zoom = zoom)"""
        )

    with open(path, "w") as f:
        f.write(content)

patch_file("app/src/main/java/com/abutorab/marks9b/ui/screens/TabulationScreen.kt", is_combined=False)
patch_file("app/src/main/java/com/abutorab/marks9b/ui/screens/CombinedTabulationScreen.kt", is_combined=True)
print("Done")
