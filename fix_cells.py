import sys

def fix_cells(path):
    with open(path, "r") as f:
        content = f.read()

    # DataCell definition
    target_datacell_def = "private fun DataCell(text: String, width: Dp, alignStart: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurface, fontWeight: FontWeight = FontWeight."
    if "zoom: Float = 1f) {" not in content:
        # replace the definition line
        if "fontWeight: FontWeight = FontWeight.Bold, localize: Boolean = true) {" in content:
            content = content.replace("fontWeight: FontWeight = FontWeight.Bold, localize: Boolean = true) {", "fontWeight: FontWeight = FontWeight.Bold, localize: Boolean = true, zoom: Float = 1f) {")
        elif "fontWeight: FontWeight = FontWeight.Normal, localize: Boolean = true) {" in content:
            content = content.replace("fontWeight: FontWeight = FontWeight.Normal, localize: Boolean = true) {", "fontWeight: FontWeight = FontWeight.Normal, localize: Boolean = true, zoom: Float = 1f) {")

    # DataCell width modifier
    target_data_width = "Box(modifier = Modifier.width(width).padding(horizontal = 4.dp)"
    replacement_data_width = "Box(modifier = Modifier.width(width * zoom).padding(horizontal = 4.dp)"
    content = content.replace(target_data_width, replacement_data_width)

    # DataCell fontSize (bodyLarge or bodyMedium)
    if "style = MaterialTheme.typography.bodyLarge," in content and "fontSize = MaterialTheme.typography.bodyLarge.fontSize * zoom" not in content:
        content = content.replace("style = MaterialTheme.typography.bodyLarge,", "style = MaterialTheme.typography.bodyLarge,\n            fontSize = MaterialTheme.typography.bodyLarge.fontSize * zoom,")
    elif "style = MaterialTheme.typography.bodyMedium," in content and "fontSize = MaterialTheme.typography.bodyMedium.fontSize * zoom" not in content:
        content = content.replace("style = MaterialTheme.typography.bodyMedium,", "style = MaterialTheme.typography.bodyMedium,\n            fontSize = MaterialTheme.typography.bodyMedium.fontSize * zoom,")

    # HeaderCell fontSize
    if "style = MaterialTheme.typography.titleSmall," in content and "fontSize = MaterialTheme.typography.titleSmall.fontSize * zoom" not in content:
        content = content.replace("style = MaterialTheme.typography.titleSmall,", "style = MaterialTheme.typography.titleSmall,\n            fontSize = MaterialTheme.typography.titleSmall.fontSize * zoom,")

    # CombinedTabulationScreen missing HeaderCell zoom params
    # We replaced HeaderCell("Total", 64.dp, zoom = zoom) but let's make sure
    content = content.replace('HeaderCell("GPA", 56.dp)', 'HeaderCell("GPA", 56.dp, zoom = zoom)')
    content = content.replace('HeaderCell("Grade", 56.dp)', 'HeaderCell("Grade", 56.dp, zoom = zoom)')
    content = content.replace('HeaderCell("Rank", 48.dp)', 'HeaderCell("Rank", 48.dp, zoom = zoom)')
    content = content.replace('HeaderCell(slot.label, slot.width)', 'HeaderCell(slot.label, slot.width, zoom = zoom)')

    with open(path, "w") as f:
        f.write(content)

fix_cells("app/src/main/java/com/abutorab/marks9b/ui/screens/TabulationScreen.kt")
fix_cells("app/src/main/java/com/abutorab/marks9b/ui/screens/CombinedTabulationScreen.kt")
print("Done")
