import sys

path = "app/src/main/java/com/abutorab/marks9b/ui/screens/CombinedTabulationScreen.kt"
with open(path, "r") as f:
    content = f.read()

target_def = "isMissing: Boolean = false"
replacement_def = "isMissing: Boolean = false,\n    zoom: Float = 1f"
content = content.replace(target_def, replacement_def)

# Add zoom to the calls of StackedRow
content = content.replace(
    'StackedRow("অর্ধ", roll, result.student.name, midR, columnSlots, horizontalScrollState)',
    'StackedRow("অর্ধ", roll, result.student.name, midR, columnSlots, horizontalScrollState, zoom = zoom)'
)
content = content.replace(
    'StackedRow("বার্ষিক", roll, "", annR, columnSlots, horizontalScrollState)',
    'StackedRow("বার্ষিক", roll, "", annR, columnSlots, horizontalScrollState, zoom = zoom)'
)
content = content.replace(
    'StackedRow("অর্ধ", roll, "-", null, columnSlots, horizontalScrollState, isMissing = true)',
    'StackedRow("অর্ধ", roll, "-", null, columnSlots, horizontalScrollState, isMissing = true, zoom = zoom)'
)
content = content.replace(
    'StackedRow("বার্ষিক", roll, "-", null, columnSlots, horizontalScrollState, isMissing = true)',
    'StackedRow("বার্ষিক", roll, "-", null, columnSlots, horizontalScrollState, isMissing = true, zoom = zoom)'
)

# And missing DataCell for Failed count in StackedRow
# In the `isMissing = false` part
target_gpa = 'DataCell(result?.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, zoom = zoom, localize = false)'
replacement_gpa = 'DataCell(if ((result?.failedCount ?: 0) > 0) result?.failedCount.toString() else "-", 52.dp, color = if ((result?.failedCount ?: 0) > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface, localize = false, zoom = zoom)\n                DataCell(result?.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, zoom = zoom, localize = false)'
content = content.replace(target_gpa, replacement_gpa)

with open(path, "w") as f:
    f.write(content)

print("Updated")
