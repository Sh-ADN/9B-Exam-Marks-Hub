import sys

path1 = "app/src/main/java/com/abutorab/marks9b/ui/screens/TabulationScreen.kt"
with open(path1, "r") as f:
    content1 = f.read()

path2 = "app/src/main/java/com/abutorab/marks9b/ui/screens/CombinedTabulationScreen.kt"
with open(path2, "r") as f:
    content2 = f.read()

# Both files need:
# 1. import androidx.compose.ui.unit.TextUnit
# 2. import androidx.compose.ui.unit.sp
# 3. Zoom controls in TopAppBar or below it
# 4. Zoom factor passed to DataCell and HeaderCell

def inject_imports(content):
    if "import androidx.compose.ui.unit.TextUnit" not in content:
        content = content.replace("import androidx.compose.ui.unit.dp", "import androidx.compose.ui.unit.dp\nimport androidx.compose.ui.unit.TextUnit\nimport androidx.compose.ui.unit.sp")
    return content

def add_zoom_state(content):
    target = "val horizontalScrollState = rememberScrollState()"
    replacement = "val horizontalScrollState = rememberScrollState()\n    val ZOOM_LEVELS = listOf(1.0f, 1.05f, 1.10f, 1.15f, 1.20f, 1.30f)\n    var zoomIndex by rememberSaveable { mutableIntStateOf(0) }\n    val zoom = ZOOM_LEVELS[zoomIndex]"
    if target in content:
        content = content.replace(target, replacement)
    
    # Needs rememberSaveable import
    if "import androidx.compose.runtime.saveable.rememberSaveable" not in content:
        content = content.replace("import androidx.compose.runtime.remember", "import androidx.compose.runtime.remember\nimport androidx.compose.runtime.saveable.rememberSaveable\nimport androidx.compose.runtime.mutableIntStateOf")
    return content

# I will write a more comprehensive patch script since there are many small changes.
