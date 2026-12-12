package com.abutorab.marks9b

import com.abutorab.marks9b.data.local.entity.MarkEntity
import com.abutorab.marks9b.data.local.entity.SheetRole
import com.abutorab.marks9b.data.local.entity.StudentEntity
import com.abutorab.marks9b.data.local.entity.SubjectCatalog
import com.abutorab.marks9b.data.local.entity.SubjectEntity
import com.abutorab.marks9b.ui.screens.CombinedStudentResult
import com.abutorab.marks9b.ui.screens.CombinedSubjectResult
import com.abutorab.marks9b.ui.screens.StudentResult
import com.abutorab.marks9b.ui.screens.SubjectResult
import com.abutorab.marks9b.ui.screens.TabulationEngine
import org.junit.Assert.*
import org.junit.Test

class TabulationEngineTest {

    private data class MarkTriple(
        val mcq: Int?,
        val written: Int?,
        val practical: Int?
    )

    private enum class StandardMarkSet {
        APLUS,
        AGRADE
    }

    private fun subjectsFor(termId: Int, idOffset: Int): List<SubjectEntity> {
        return SubjectCatalog.subjects.mapIndexed { index, data ->
            SubjectEntity(
                id = idOffset + index + 1,
                termId = termId,
                name = data.name,
                sheetTabName = data.sheetTabName,
                sheetRole = data.sheetRole,
                applicabilityType = data.applicabilityType,
                applicabilityValue = data.applicabilityValue,
                fullMarks = data.fullMarks,
                mcqMax = data.mcqMax,
                writtenMax = data.writtenMax,
                practicalMax = data.practicalMax
            )
        }
    }

    private fun student(id: Int, roll: Int): StudentEntity =
        StudentEntity(
            id = id,
            yearId = 1,
            roll = roll,
            name = "S$roll",
            religion = "I",
            group = "S",
            optionalType = "S"
        )

    private fun mark(
        studentId: Int,
        subjectId: Int,
        mcq: Int?,
        written: Int?,
        practical: Int?
    ): MarkEntity = MarkEntity(
        studentId = studentId,
        subjectId = subjectId,
        mcqMarks = mcq,
        writtenMarks = written,
        practicalMarks = practical,
        isSynced = true
    )

    private fun subjectByKey(subjects: List<SubjectEntity>, key: String): SubjectEntity {
        return when (key) {
            "Bangla 1st" -> subjects.first { it.sheetRole == SheetRole.BANGLA1.name }
            "Bangla 2nd" -> subjects.first { it.sheetRole == SheetRole.BANGLA2.name }
            "English 1st" -> subjects.first { it.sheetRole == SheetRole.ENG1.name }
            "English 2nd" -> subjects.first { it.sheetRole == SheetRole.ENG2.name }
            "Mathematics" -> subjects.first { it.sheetRole == SheetRole.MATH.name }
            "ICT" -> subjects.first { it.sheetRole == SheetRole.ICT.name }
            "Islam" -> subjects.first {
                it.sheetRole == SheetRole.RELIGION.name && it.applicabilityValue == "I"
            }
            "BGS" -> subjects.first {
                it.sheetRole == SheetRole.BGS_OR_SCIENCE.name && it.applicabilityValue == "S"
            }
            "Physics" -> subjects.first {
                it.sheetRole == SheetRole.ELECTIVE1.name && it.applicabilityValue == "S"
            }
            "Chemistry" -> subjects.first {
                it.sheetRole == SheetRole.ELECTIVE2.name && it.applicabilityValue == "S"
            }
            "Biology" -> subjects.first {
                it.sheetRole == SheetRole.ELECTIVE3.name && it.applicabilityValue == "S"
            }
            "Higher Mathematics" -> subjects.first {
                it.sheetRole == SheetRole.OPTIONAL.name && it.applicabilityValue == "S"
            }
            else -> throw IllegalArgumentException("Unknown subject key: $key")
        }
    }

    private fun standardMarksMap(set: StandardMarkSet): Map<String, MarkTriple> {
        return when (set) {
            StandardMarkSet.APLUS -> linkedMapOf(
                "Bangla 1st" to MarkTriple(25, 60, null),
                "Bangla 2nd" to MarkTriple(25, 60, null),
                "English 1st" to MarkTriple(null, 85, null),
                "English 2nd" to MarkTriple(null, 85, null),
                "Mathematics" to MarkTriple(25, 60, null),
                "ICT" to MarkTriple(20, null, 20),
                "Islam" to MarkTriple(25, 60, null),
                "BGS" to MarkTriple(25, 60, null),
                "Physics" to MarkTriple(20, 40, 20),
                "Chemistry" to MarkTriple(20, 40, 20),
                "Biology" to MarkTriple(20, 40, 20),
                "Higher Mathematics" to MarkTriple(20, 40, 20)
            )
            StandardMarkSet.AGRADE -> linkedMapOf(
                "Bangla 1st" to MarkTriple(20, 50, null),
                "Bangla 2nd" to MarkTriple(20, 50, null),
                "English 1st" to MarkTriple(null, 70, null),
                "English 2nd" to MarkTriple(null, 70, null),
                "Mathematics" to MarkTriple(20, 50, null),
                "ICT" to MarkTriple(18, null, 17),
                "Islam" to MarkTriple(20, 50, null),
                "BGS" to MarkTriple(20, 50, null),
                "Physics" to MarkTriple(18, 36, 16),
                "Chemistry" to MarkTriple(18, 36, 16),
                "Biology" to MarkTriple(18, 36, 16),
                "Higher Mathematics" to MarkTriple(18, 36, 16)
            )
        }
    }

    private fun marksFor(
        studentId: Int,
        set: StandardMarkSet,
        subjects: List<SubjectEntity>,
        overrides: Map<String, MarkTriple?> = emptyMap()
    ): List<MarkEntity> {
        val base = standardMarksMap(set)
        return base.entries.mapNotNull { (key, defaultTriple) ->
            val triple = if (overrides.containsKey(key)) overrides[key] else defaultTriple
            if (triple == null) {
                null
            } else {
                val sub = subjectByKey(subjects, key)
                mark(studentId, sub.id, triple.mcq, triple.written, triple.practical)
            }
        }
    }

    private fun computeSingle(
        set: StandardMarkSet = StandardMarkSet.APLUS,
        overrides: Map<String, MarkTriple?> = emptyMap()
    ): StudentResult {
        val subjects = subjectsFor(termId = 1, idOffset = 0)
        val stu = student(id = 1, roll = 1)
        val marks = marksFor(studentId = 1, set = set, subjects = subjects, overrides = overrides)
        return TabulationEngine.compute(listOf(stu), subjects, marks).single()
    }

    private fun StudentResult.subjectResultByRole(role: SheetRole): SubjectResult =
        subjectResults.first { it.subject.sheetRole == role.name }

    private fun CombinedStudentResult.combinedSubjectByRole(role: String): CombinedSubjectResult =
        subjectResults.first { it.sheetRole == role }

    private fun computeCombinedSingle(
        midOverrides: Map<String, MarkTriple?> = emptyMap(),
        annualOverrides: Map<String, MarkTriple?> = emptyMap()
    ): CombinedStudentResult {
        val midSubjects = subjectsFor(termId = 1, idOffset = 0)
        val annualSubjects = subjectsFor(termId = 2, idOffset = 100)
        val stu = student(id = 1, roll = 1)
        val midMarks = marksFor(1, StandardMarkSet.APLUS, midSubjects, midOverrides)
        val annualMarks = marksFor(1, StandardMarkSet.APLUS, annualSubjects, annualOverrides)
        return TabulationEngine.computeCombined(
            students = listOf(stu),
            midSubjects = midSubjects,
            midMarks = midMarks,
            annualSubjects = annualSubjects,
            annualMarks = annualMarks
        ).single()
    }

    // --- SINGLE-TERM TESTS ---

    @Test
    fun test01_aplusUnchanged() {
        val result = computeSingle(StandardMarkSet.APLUS)
        assertEquals(955, result.grandTotal)
        assertEquals(0, result.failedCount)
        assertEquals(5.00, result.gpa!!, 0.001)
        assertEquals("A+", result.letterGrade)
        assertEquals(1, result.position)
    }

    @Test
    fun test02_math32FailsStudent() {
        val result = computeSingle(
            overrides = mapOf("Mathematics" to MarkTriple(10, 22, null))
        )
        assertEquals("F", result.subjectResultByRole(SheetRole.MATH).letterGrade)
        assertEquals(1, result.failedCount)
        assertEquals(0.00, result.gpa!!, 0.001)
        assertEquals("F", result.letterGrade)
    }

    @Test
    fun test03_math33PassesWithD() {
        val result = computeSingle(
            overrides = mapOf("Mathematics" to MarkTriple(10, 23, null))
        )
        val math = result.subjectResultByRole(SheetRole.MATH)
        assertEquals("D", math.letterGrade)
        assertEquals(1.0, math.gradePoint, 0.001)
        assertEquals(0, result.failedCount)
        assertEquals(4.89, result.gpa!!, 0.001)
        assertEquals("A", result.letterGrade)
    }

    @Test
    fun test04_mathFailsWhenMcqBelow10() {
        val result = computeSingle(
            overrides = mapOf("Mathematics" to MarkTriple(5, 28, null))
        )
        assertEquals("F", result.subjectResultByRole(SheetRole.MATH).letterGrade)
        assertEquals(1, result.failedCount)
    }

    @Test
    fun test05_math79IsGradeA() {
        val result = computeSingle(
            overrides = mapOf("Mathematics" to MarkTriple(25, 54, null))
        )
        val math = result.subjectResultByRole(SheetRole.MATH)
        assertEquals("A", math.letterGrade)
        assertEquals(4.0, math.gradePoint, 0.001)
    }

    @Test
    fun test06_math80IsGradeAPlus() {
        val result = computeSingle(
            overrides = mapOf("Mathematics" to MarkTriple(25, 55, null))
        )
        val math = result.subjectResultByRole(SheetRole.MATH)
        assertEquals("A+", math.letterGrade)
        assertEquals(5.0, math.gradePoint, 0.001)
    }

    @Test
    fun test07_ict16PassesWithD() {
        val result = computeSingle(
            overrides = mapOf("ICT" to MarkTriple(8, null, 8))
        )
        assertEquals("D", result.subjectResultByRole(SheetRole.ICT).letterGrade)
        assertEquals(0, result.failedCount)
        assertEquals(4.89, result.gpa!!, 0.001)
    }

    @Test
    fun test08_ictFailsWhenPracticalBelow8() {
        val result = computeSingle(
            overrides = mapOf("ICT" to MarkTriple(9, null, 7))
        )
        assertEquals("F", result.subjectResultByRole(SheetRole.ICT).letterGrade)
        assertEquals(1, result.failedCount)
    }

    @Test
    fun test09_optionalSubjectFailDoesNotFailStudent() {
        val result = computeSingle(
            overrides = mapOf("Higher Mathematics" to MarkTriple(5, 40, 20))
        )
        assertEquals("F", result.subjectResultByRole(SheetRole.OPTIONAL).letterGrade)
        assertEquals(0, result.failedCount)
        assertEquals(5.00, result.gpa!!, 0.001)
    }

    @Test
    fun test10_agradeWithOptionalBonus() {
        val result = computeSingle(StandardMarkSet.AGRADE)
        assertEquals(805, result.grandTotal)
        assertEquals(4.22, result.gpa!!, 0.001)
        assertEquals("A", result.letterGrade)
        assertEquals(0, result.failedCount)
    }

    @Test
    fun test11_agradeWithNoOptionalMark() {
        val result = computeSingle(
            set = StandardMarkSet.AGRADE,
            overrides = mapOf("Higher Mathematics" to null)
        )
        assertEquals(735, result.grandTotal)
        assertEquals(4.00, result.gpa!!, 0.001)
        assertEquals("", result.subjectResultByRole(SheetRole.OPTIONAL).letterGrade)
    }

    @Test
    fun test12_banglaCombinedPassesEvenWhenPaper1Below33() {
        val result = computeSingle(
            overrides = mapOf(
                "Bangla 1st" to MarkTriple(10, 20, null),
                "Bangla 2nd" to MarkTriple(12, 28, null)
            )
        )
        assertEquals(0, result.failedCount)
        assertEquals(4.89, result.gpa!!, 0.001)
        assertEquals("F", result.subjectResultByRole(SheetRole.BANGLA1).letterGrade)
    }

    @Test
    fun test13_banglaCombined65Fails() {
        val result = computeSingle(
            overrides = mapOf(
                "Bangla 1st" to MarkTriple(10, 20, null),
                "Bangla 2nd" to MarkTriple(12, 23, null)
            )
        )
        assertEquals(1, result.failedCount)
        assertEquals(0.00, result.gpa!!, 0.001)
    }

    @Test
    fun test14_banglaCombined100FailsWhenCombinedCqBelow46() {
        val result = computeSingle(
            overrides = mapOf(
                "Bangla 1st" to MarkTriple(30, 20, null),
                "Bangla 2nd" to MarkTriple(30, 20, null)
            )
        )
        assertEquals(1, result.failedCount)
    }

    @Test
    fun test15_englishCombined66Passes() {
        val result = computeSingle(
            overrides = mapOf(
                "English 1st" to MarkTriple(null, 33, null),
                "English 2nd" to MarkTriple(null, 33, null)
            )
        )
        assertEquals(0, result.failedCount)
        assertEquals(4.89, result.gpa!!, 0.001)
    }

    @Test
    fun test16_englishCombined65Fails() {
        val result = computeSingle(
            overrides = mapOf(
                "English 1st" to MarkTriple(null, 33, null),
                "English 2nd" to MarkTriple(null, 32, null)
            )
        )
        assertEquals(1, result.failedCount)
    }

    // --- POSITION TEST ---

    @Test
    fun test17_positionsAndTieBreaking() {
        val subjects = subjectsFor(termId = 1, idOffset = 0)
        val students = (1..6).map { student(id = it, roll = it) }
        val marks = buildList {
            addAll(marksFor(1, StandardMarkSet.APLUS, subjects))
            addAll(marksFor(2, StandardMarkSet.APLUS, subjects))
            addAll(
                marksFor(
                    3,
                    StandardMarkSet.APLUS,
                    subjects,
                    mapOf("Mathematics" to MarkTriple(25, 65, null))
                )
            )
            addAll(
                marksFor(
                    4,
                    StandardMarkSet.APLUS,
                    subjects,
                    mapOf("Mathematics" to MarkTriple(10, 22, null))
                )
            )
            addAll(
                marksFor(
                    5,
                    StandardMarkSet.APLUS,
                    subjects,
                    mapOf(
                        "Mathematics" to MarkTriple(10, 22, null),
                        "Islam" to MarkTriple(10, 22, null)
                    )
                )
            )
            // Roll 6: no marks at all
        }

        val resultsByRoll = TabulationEngine.compute(students, subjects, marks).associateBy { it.student.roll }

        val r1 = resultsByRoll.getValue(1)
        val r2 = resultsByRoll.getValue(2)
        val r3 = resultsByRoll.getValue(3)
        val r4 = resultsByRoll.getValue(4)
        val r5 = resultsByRoll.getValue(5)
        val r6 = resultsByRoll.getValue(6)

        assertEquals(960, r3.grandTotal)
        assertEquals(1, r3.position)

        assertEquals(955, r1.grandTotal)
        assertEquals(5.00, r1.gpa!!, 0.001)
        assertEquals(2, r1.position)

        assertEquals(955, r2.grandTotal)
        assertEquals(5.00, r2.gpa!!, 0.001)
        assertEquals(3, r2.position)

        assertEquals(1, r4.failedCount)
        assertEquals(4, r4.position)

        assertEquals(2, r5.failedCount)
        assertEquals(5, r5.position)

        assertEquals(0, r6.grandTotal)
        assertNull(r6.gpa)
        assertNull(r6.position)
    }

    // --- COMBINED TESTS ---

    @Test
    fun testC1_combinedAplusBothTerms() {
        val result = computeCombinedSingle()
        assertEquals(955.0, result.grandTotal, 0.0001)
        assertEquals(0, result.failedCount)
        assertEquals(5.0, result.gpa!!, 0.0001)
        assertEquals("A+", result.letterGrade)
        assertEquals(1, result.position)
    }

    @Test
    fun testC2_combinedMath32Point5Fails() {
        val result = computeCombinedSingle(
            midOverrides = mapOf("Mathematics" to MarkTriple(10, 22, null)),
            annualOverrides = mapOf("Mathematics" to MarkTriple(10, 23, null))
        )
        val math = result.combinedSubjectByRole("MATH")
        assertEquals(32.5, math.total, 0.0001)
        assertEquals("F", math.letterGrade)
        assertEquals(1, result.failedCount)
    }

    @Test
    fun testC3_combinedMath79Point5IsGradeA() {
        val result = computeCombinedSingle(
            midOverrides = mapOf("Mathematics" to MarkTriple(25, 54, null)),
            annualOverrides = mapOf("Mathematics" to MarkTriple(25, 55, null))
        )
        val math = result.combinedSubjectByRole("MATH")
        assertEquals(79.5, math.total, 0.0001)
        assertEquals("A", math.letterGrade)
        assertEquals(4.0, math.gradePoint, 0.0001)
    }

    @Test
    fun testC4_combinedMathMissingMidCountsAsZero() {
        val result = computeCombinedSingle(
            midOverrides = mapOf("Mathematics" to null),
            annualOverrides = mapOf("Mathematics" to MarkTriple(25, 55, null))
        )
        val math = result.combinedSubjectByRole("MATH")
        assertEquals(40.0, math.total, 0.0001)
        assertEquals("C", math.letterGrade)
    }

    @Test
    fun testC5_combinedMath33Point0PassesWithD() {
        val result = computeCombinedSingle(
            midOverrides = mapOf("Mathematics" to MarkTriple(10, 22, null)),
            annualOverrides = mapOf("Mathematics" to MarkTriple(10, 24, null))
        )
        val math = result.combinedSubjectByRole("MATH")
        assertEquals(33.0, math.total, 0.0001)
        assertEquals("D", math.letterGrade)
    }

    @Test
    fun testC6_combinedIct16Point5PassesWithD() {
        val result = computeCombinedSingle(
            midOverrides = mapOf("ICT" to MarkTriple(8, null, 8)),
            annualOverrides = mapOf("ICT" to MarkTriple(9, null, 8))
        )
        val ict = result.combinedSubjectByRole("ICT")
        assertEquals(16.5, ict.total, 0.0001)
        assertEquals("D", ict.letterGrade)
    }

    @Test
    fun testC7_combinedGpaRoundedToTwoDecimals() {
        val result = computeCombinedSingle(
            midOverrides = mapOf("Mathematics" to MarkTriple(10, 23, null)),
            annualOverrides = mapOf("Mathematics" to MarkTriple(10, 23, null))
        )
        val math = result.combinedSubjectByRole("MATH")
        assertEquals(33.0, math.total, 0.0001)
        assertEquals("D", math.letterGrade)
        assertEquals(0, result.failedCount)
        assertEquals(4.89, result.gpa!!, 1e-9)
        assertEquals("A", result.letterGrade)
    }
}
