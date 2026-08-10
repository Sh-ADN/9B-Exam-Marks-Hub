import sys

path = "app/src/main/java/com/abutorab/marks9b/ui/screens/TabulationEngine.kt"
with open(path, "r") as f:
    content = f.read()

# Update letterGrade
content = content.replace(
    "fun letterGrade(total: Int, fullMarks: Int, sheetRole: SheetRole): String {",
    "fun letterGrade(total: Int, fullMarks: Int, sheetRole: SheetRole, hasMarksForSubject: Boolean = false): String {"
)
content = content.replace(
    "if (total == 0) return \"\"",
    "if (total == 0 && !hasMarksForSubject) return \"\""
)

# Update letterGradeDouble
content = content.replace(
    "fun letterGradeDouble(total: Double, fullMarks: Int, sheetRole: SheetRole): String {",
    "fun letterGradeDouble(total: Double, fullMarks: Int, sheetRole: SheetRole, hasMarksForSubject: Boolean = false): String {"
)
content = content.replace(
    "if (total <= 0.0) return \"\"",
    "if (total <= 0.0 && !hasMarksForSubject) return \"\""
)

# Update compute
target_compute_start = "    fun compute(students: List<StudentEntity>, subjects: List<SubjectEntity>, marks: List<MarkEntity>): List<StudentResult> {"
replacement_compute_start = """    fun compute(students: List<StudentEntity>, subjects: List<SubjectEntity>, marks: List<MarkEntity>): List<StudentResult> {
        val subjectsWithMarks = marks.map { it.subjectId }.toSet()"""
content = content.replace(target_compute_start, replacement_compute_start)

# Update call to letterGrade in compute
content = content.replace(
    "val rawLg = letterGrade(total, subject.fullMarks, sheetRole)",
    "val hasMarksForSubject = subjectsWithMarks.contains(subject.id)\n                val rawLg = letterGrade(total, subject.fullMarks, sheetRole, hasMarksForSubject)"
)

# Update computeCombined
target_compute_combined_start = """    fun computeCombined(
        students: List<StudentEntity>,
        midSubjects: List<SubjectEntity>,
        midMarks: List<MarkEntity>,
        annualSubjects: List<SubjectEntity>,
        annualMarks: List<MarkEntity>
    ): List<CombinedStudentResult> {"""
replacement_compute_combined_start = """    fun computeCombined(
        students: List<StudentEntity>,
        midSubjects: List<SubjectEntity>,
        midMarks: List<MarkEntity>,
        annualSubjects: List<SubjectEntity>,
        annualMarks: List<MarkEntity>
    ): List<CombinedStudentResult> {
        val midSubjectsWithMarks = midMarks.map { it.subjectId }.toSet()
        val annualSubjectsWithMarks = annualMarks.map { it.subjectId }.toSet()"""
content = content.replace(target_compute_combined_start, replacement_compute_combined_start)

# Update call to letterGradeDouble in computeCombined
target_lg_double = "val rawLg = letterGradeDouble(cTotal, referenceSubject.fullMarks, sheetRole)"
replacement_lg_double = """val hasMarksForMidSubject = m?.subject?.id?.let { midSubjectsWithMarks.contains(it) } ?: false
                val hasMarksForAnnSubject = a?.subject?.id?.let { annualSubjectsWithMarks.contains(it) } ?: false
                val hasMarksForSubject = hasMarksForMidSubject || hasMarksForAnnSubject
                val rawLg = letterGradeDouble(cTotal, referenceSubject.fullMarks, sheetRole, hasMarksForSubject)"""
content = content.replace(target_lg_double, replacement_lg_double)

with open(path, "w") as f:
    f.write(content)
print("Updated successfully.")
