import sys

def add_zoom(path):
    with open(path, "r") as f:
        content = f.read()

    # DataCell signature in TabulationScreen
    content = content.replace(
        "fontWeight: FontWeight = FontWeight.Bold, localize: Boolean = true) {",
        "fontWeight: FontWeight = FontWeight.Bold, localize: Boolean = true, zoom: Float = 1f) {"
    )

    # DataCell signature in CombinedTabulationScreen
    content = content.replace(
        "fontWeight: FontWeight = FontWeight.Normal, localize: Boolean = true) {",
        "fontWeight: FontWeight = FontWeight.Normal, localize: Boolean = true, zoom: Float = 1f) {"
    )

    with open(path, "w") as f:
        f.write(content)

add_zoom("app/src/main/java/com/abutorab/marks9b/ui/screens/TabulationScreen.kt")
add_zoom("app/src/main/java/com/abutorab/marks9b/ui/screens/CombinedTabulationScreen.kt")
print("Done")
