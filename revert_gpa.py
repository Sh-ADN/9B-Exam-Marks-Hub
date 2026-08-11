import sys

def patch_tabulation():
    path = "app/src/main/java/com/abutorab/marks9b/ui/screens/TabulationScreen.kt"
    with open(path, "r") as f:
        content = f.read()

    target = 'DataCell(if (result.failedCount > 0) "${result.failedCount}F" else result.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, localize = false, zoom = zoom)'
    replacement = 'DataCell(result.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, localize = false, zoom = zoom)'
    if target in content:
        content = content.replace(target, replacement)
    else:
        print("TabulationScreen GPA target not found")

    with open(path, "w") as f:
        f.write(content)

def patch_combined():
    path = "app/src/main/java/com/abutorab/marks9b/ui/screens/CombinedTabulationScreen.kt"
    with open(path, "r") as f:
        content = f.read()

    target1 = 'DataCell(if (result.failedCount > 0) "${result.failedCount}F" else result.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, zoom = zoom, localize = false)'
    replacement1 = 'DataCell(result.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, zoom = zoom, localize = false)'
    if target1 in content:
        content = content.replace(target1, replacement1)
    else:
        print("CombinedTabulationScreen GPA target 1 not found")

    target2 = 'DataCell(if ((result?.failedCount ?: 0) > 0) "${result?.failedCount}F" else result?.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, zoom = zoom, localize = false)'
    replacement2 = 'DataCell(result?.gpa?.let { "%.2f".format(it) } ?: "-", 56.dp, color = MaterialTheme.colorScheme.tertiary, zoom = zoom, localize = false)'
    if target2 in content:
        content = content.replace(target2, replacement2)
    else:
        print("CombinedTabulationScreen GPA target 2 not found")

    with open(path, "w") as f:
        f.write(content)

patch_tabulation()
patch_combined()
print("Done")
