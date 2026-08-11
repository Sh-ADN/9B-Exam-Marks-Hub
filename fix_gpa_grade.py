import sys

def patch_tabulation():
    path = "app/src/main/java/com/abutorab/marks9b/ui/screens/TabulationScreen.kt"
    with open(path, "r") as f:
        content = f.read()

    # Target: TabulationScreen DataCells
    target_block = """                                    DataCell(result.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, localize = false, zoom = zoom)
                                    DataCell(
                                        result.letterGrade.ifEmpty { "-" },
                                        56.dp,
                                        color = if (result.letterGrade == "F") FailRed else MaterialTheme.colorScheme.onSurface,
                                        localize = false,
                                        zoom = zoom
                                    )"""
    replacement_block = """                                    DataCell(if (result.failedCount > 0) "${result.failedCount}F" else result.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, localize = false, zoom = zoom)
                                    DataCell(
                                        if (result.failedCount > 0) "${result.failedCount}F" else result.letterGrade.ifEmpty { "-" },
                                        56.dp,
                                        color = if (result.failedCount > 0) FailRed else MaterialTheme.colorScheme.onSurface,
                                        localize = false,
                                        zoom = zoom
                                    )"""
    if target_block in content:
        content = content.replace(target_block, replacement_block)
    else:
        print("TabulationScreen block not found!")

    with open(path, "w") as f:
        f.write(content)

def patch_combined():
    path = "app/src/main/java/com/abutorab/marks9b/ui/screens/CombinedTabulationScreen.kt"
    with open(path, "r") as f:
        content = f.read()

    # 1. Main LazyColumn DataCells
    target_block1 = """                                        DataCell(result.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, zoom = zoom, localize = false)
                                        DataCell(
                                            result.letterGrade.ifEmpty { "-" }, 56.dp,
                                            color = if (result.letterGrade == "F") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            zoom = zoom,
                                            localize = false
                                        )"""
    replacement_block1 = """                                        DataCell(if (result.failedCount > 0) "${result.failedCount}F" else result.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, zoom = zoom, localize = false)
                                        DataCell(
                                            if (result.failedCount > 0) "${result.failedCount}F" else result.letterGrade.ifEmpty { "-" }, 56.dp,
                                            color = if (result.failedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            zoom = zoom,
                                            localize = false
                                        )"""
    if target_block1 in content:
        content = content.replace(target_block1, replacement_block1)
    else:
        print("CombinedTabulationScreen block 1 not found!")

    # 2. StackedRow DataCells
    # I'll replace everything after DataCell(result?.grandTotal... to the end of the StackedRow block
    target_block2 = """                DataCell(result?.grandTotal?.toString() ?: "-", 64.dp, fontWeight = FontWeight.Bold)
                DataCell(result?.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, localize = false)
                DataCell(
                    result?.letterGrade?.ifEmpty { "-" } ?: "-", 56.dp,
                    color = if (result?.letterGrade == "F") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold, localize = false
                )
                DataCell(result?.position?.toString() ?: "-", 48.dp, localize = false)"""
    replacement_block2 = """                DataCell(result?.grandTotal?.toString() ?: "-", 64.dp, fontWeight = FontWeight.Bold, zoom = zoom)
                DataCell(if ((result?.failedCount ?: 0) > 0) result?.failedCount.toString() else "-", 52.dp, color = if ((result?.failedCount ?: 0) > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface, localize = false, zoom = zoom)
                DataCell(if ((result?.failedCount ?: 0) > 0) "${result?.failedCount}F" else result?.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, zoom = zoom, localize = false)
                DataCell(
                    if ((result?.failedCount ?: 0) > 0) "${result?.failedCount}F" else result?.letterGrade?.ifEmpty { "-" } ?: "-", 56.dp,
                    color = if ((result?.failedCount ?: 0) > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold, localize = false, zoom = zoom
                )
                DataCell(result?.position?.toString() ?: "-", 48.dp, localize = false, zoom = zoom)"""
    if target_block2 in content:
        content = content.replace(target_block2, replacement_block2)
    else:
        print("CombinedTabulationScreen block 2 not found!")

    with open(path, "w") as f:
        f.write(content)

patch_tabulation()
patch_combined()
print("Done")
