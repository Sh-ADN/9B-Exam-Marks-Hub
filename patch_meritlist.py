import sys

path = "app/src/main/java/com/abutorab/marks9b/ui/screens/MeritListScreen.kt"
with open(path, "r") as f:
    content = f.read()

target_header = """                TableHeaderCellM("Total", Modifier.width(52.dp))
                TableHeaderCellM("GPA", Modifier.width(48.dp))
            }"""
replacement_header = """                TableHeaderCellM("Total", Modifier.width(52.dp))
                TableHeaderCellM("GPA", Modifier.width(48.dp))
                TableHeaderCellM("Grade", Modifier.width(48.dp))
            }"""

if target_header in content:
    content = content.replace(target_header, replacement_header)
else:
    print("Header not found")

target_value = """                    TableValueCellM(
                        e.gpa?.let { "%.2f".format(it) } ?: "-",
                        Modifier.width(48.dp),
                        color = if (e.failedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                    )
                }"""
replacement_value = """                    TableValueCellM(
                        e.gpa?.let { "%.2f".format(it) } ?: "-",
                        Modifier.width(48.dp),
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    TableValueCellM(
                        if (e.failedCount > 0) "${e.failedCount}F" else e.letterGrade.ifEmpty { "-" },
                        Modifier.width(48.dp),
                        color = if (e.failedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        bold = true
                    )
                }"""

if target_value in content:
    content = content.replace(target_value, replacement_value)
else:
    print("Value not found")

with open(path, "w") as f:
    f.write(content)
print("Done")
