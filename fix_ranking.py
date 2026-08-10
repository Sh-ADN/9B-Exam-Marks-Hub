import sys

# TabulationEngine.kt
path1 = "app/src/main/java/com/abutorab/marks9b/ui/screens/TabulationEngine.kt"
with open(path1, "r") as f:
    content1 = f.read()

target1 = """                val rank = studentResults.count {
                    if (it.failedCount < result.failedCount) {
                        true
                    } else if (it.failedCount == result.failedCount) {
                        if (result.failedCount == 0) {
                            val itGpa = it.gpa ?: 0.0
                            val resultGpa = result.gpa ?: 0.0
                            (itGpa > resultGpa) || (itGpa == resultGpa && it.grandTotal > result.grandTotal)
                        } else {
                            it.grandTotal > result.grandTotal
                        }
                    } else {
                        false
                    }
                } + 1"""

replacement1 = """                val rank = studentResults.count {
                    if (it.failedCount < result.failedCount) {
                        true
                    } else if (it.failedCount == result.failedCount) {
                        if (result.failedCount == 0) {
                            val itGpa = it.gpa ?: 0.0
                            val resultGpa = result.gpa ?: 0.0
                            if (itGpa > resultGpa) true
                            else if (itGpa == resultGpa && it.grandTotal > result.grandTotal) true
                            else if (itGpa == resultGpa && it.grandTotal == result.grandTotal) it.student.roll < result.student.roll
                            else false
                        } else {
                            if (it.grandTotal > result.grandTotal) true
                            else if (it.grandTotal == result.grandTotal) it.student.roll < result.student.roll
                            else false
                        }
                    } else {
                        false
                    }
                } + 1"""

if target1 in content1:
    content1 = content1.replace(target1, replacement1)
    with open(path1, "w") as f:
        f.write(content1)
    print("Updated TabulationEngine")
else:
    print("Target not found in TabulationEngine")

# MeritListEngine.kt
path2 = "app/src/main/java/com/abutorab/marks9b/ui/screens/MeritListEngine.kt"
with open(path2, "r") as f:
    content2 = f.read()

target2 = """                val betterCount = eligible.count {
                    if (it.failedCount < result.failedCount) {
                        true
                    } else if (it.failedCount == result.failedCount) {
                        if (result.failedCount == 0) {
                            val itGpa = it.gpa ?: 0.0
                            val resultGpa = result.gpa ?: 0.0
                            (itGpa > resultGpa) || (itGpa == resultGpa && it.grandTotal > result.grandTotal)
                        } else {
                            it.grandTotal > result.grandTotal
                        }
                    } else {
                        false
                    }
                }"""

replacement2 = """                val betterCount = eligible.count {
                    if (it.failedCount < result.failedCount) {
                        true
                    } else if (it.failedCount == result.failedCount) {
                        if (result.failedCount == 0) {
                            val itGpa = it.gpa ?: 0.0
                            val resultGpa = result.gpa ?: 0.0
                            if (itGpa > resultGpa) true
                            else if (itGpa == resultGpa && it.grandTotal > result.grandTotal) true
                            else if (itGpa == resultGpa && it.grandTotal == result.grandTotal) it.student.roll < result.student.roll
                            else false
                        } else {
                            if (it.grandTotal > result.grandTotal) true
                            else if (it.grandTotal == result.grandTotal) it.student.roll < result.student.roll
                            else false
                        }
                    } else {
                        false
                    }
                }"""

if target2 in content2:
    content2 = content2.replace(target2, replacement2)
    with open(path2, "w") as f:
        f.write(content2)
    print("Updated MeritListEngine")
else:
    print("Target not found in MeritListEngine")
