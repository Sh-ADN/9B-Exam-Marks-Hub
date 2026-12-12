package com.abutorab.marks9b.data.remote

import com.abutorab.marks9b.data.local.entity.OptionalType
import com.abutorab.marks9b.data.local.entity.Religion
import com.abutorab.marks9b.data.local.entity.StudentEntity
import com.abutorab.marks9b.data.local.entity.StudentGroup
import com.abutorab.marks9b.ui.screens.MAX_REASONABLE_ROLL

data class InvalidRosterEntry(
    val entry: SheetsSyncService.RosterEntry,
    val reasons: List<String>,
    val customMessage: String? = null
) {
    fun formatMessage(): String = customMessage ?: "Roll ${entry.roll}: ${reasons.joinToString(", ")}"
}

data class SubjectChangingUpdate(
    val local: StudentEntity,
    val normalizedEntry: SheetsSyncService.RosterEntry,
    val changesDescription: String,
    val nameChanged: Boolean
)

data class RosterDiff(
    val toInsert: List<SheetsSyncService.RosterEntry>,
    val incompleteInSheet: List<SheetsSyncService.RosterEntry>,
    val toUpdate: List<Pair<StudentEntity, SheetsSyncService.RosterEntry>>,
    val missingLocally: List<StudentEntity>,
    val invalidEntries: List<InvalidRosterEntry> = emptyList(),
    val nameOnlyUpdates: List<Pair<StudentEntity, SheetsSyncService.RosterEntry>> = emptyList(),
    val subjectChangingUpdates: List<SubjectChangingUpdate> = emptyList(),
    val invalidRowCount: Int = invalidEntries.size
)

object RosterSync {
    private val validReligions = Religion.values().map { it.code }.toSet()
    private val validGroups = StudentGroup.values().map { it.code }.toSet()
    private val validOptionalTypes = OptionalType.values().map { it.code }.toSet()

    fun diff(localStudents: List<StudentEntity>, fetchedRoster: List<SheetsSyncService.RosterEntry>): RosterDiff {
        val localByRoll = localStudents.associateBy { it.roll }
        val fetchedRolls = fetchedRoster.map { it.roll }.toSet()
        val rollCounts = fetchedRoster.groupingBy { it.roll }.eachCount()
        val reportedDuplicateRolls = mutableSetOf<Int>()

        val toInsert = mutableListOf<SheetsSyncService.RosterEntry>()
        val incompleteInSheet = mutableListOf<SheetsSyncService.RosterEntry>()
        val invalidEntries = mutableListOf<InvalidRosterEntry>()
        var invalidRowCount = 0
        val toUpdate = mutableListOf<Pair<StudentEntity, SheetsSyncService.RosterEntry>>()
        val nameOnlyUpdates = mutableListOf<Pair<StudentEntity, SheetsSyncService.RosterEntry>>()
        val subjectChangingUpdates = mutableListOf<SubjectChangingUpdate>()

        for (rawEntry in fetchedRoster) {
            val rollCount = rollCounts[rawEntry.roll] ?: 1
            if (rollCount > 1) {
                invalidRowCount++
                if (reportedDuplicateRolls.add(rawEntry.roll)) {
                    val msg = "Roll ${rawEntry.roll} appears $rollCount times in the sheet"
                    invalidEntries.add(
                        InvalidRosterEntry(
                            entry = rawEntry,
                            reasons = listOf("appears $rollCount times in the sheet"),
                            customMessage = msg
                        )
                    )
                }
                continue
            }

            if (rawEntry.roll > MAX_REASONABLE_ROLL) {
                invalidRowCount++
                invalidEntries.add(
                    InvalidRosterEntry(
                        entry = rawEntry,
                        reasons = listOf("larger than $MAX_REASONABLE_ROLL — check Tabulation_Sheet")
                    )
                )
                continue
            }

            val normReligion = rawEntry.religion.trim().uppercase()
            val normGroup = rawEntry.group.trim().uppercase()
            val normOptional = rawEntry.optionalType.trim().uppercase()
            val normalizedEntry = rawEntry.copy(
                religion = normReligion,
                group = normGroup,
                optionalType = normOptional
            )

            val reasons = mutableListOf<String>()
            if (normReligion !in validReligions) {
                reasons.add("religion '${rawEntry.religion.trim()}' is not I/H/B")
            }
            if (normGroup !in validGroups) {
                reasons.add("group '${rawEntry.group.trim()}' is not S/C/A")
            }
            if (normOptional !in validOptionalTypes) {
                reasons.add("optionalType '${rawEntry.optionalType.trim()}' is not S/N")
            }

            if (reasons.isNotEmpty()) {
                invalidRowCount++
                invalidEntries.add(InvalidRosterEntry(rawEntry, reasons))
                if (rawEntry.roll !in localByRoll.keys &&
                    (normReligion.isBlank() || normGroup.isBlank() || normOptional.isBlank())
                ) {
                    incompleteInSheet.add(rawEntry)
                }
                continue
            }

            val local = localByRoll[normalizedEntry.roll]
            if (local == null) {
                toInsert.add(normalizedEntry)
            } else {
                val nameChanged = local.name != normalizedEntry.name
                val changeParts = mutableListOf<String>()
                if (local.religion != normalizedEntry.religion) {
                    changeParts.add("religion ${local.religion} \u2192 ${normalizedEntry.religion}")
                }
                if (local.group != normalizedEntry.group) {
                    changeParts.add("group ${local.group} \u2192 ${normalizedEntry.group}")
                }
                if (local.optionalType != normalizedEntry.optionalType) {
                    changeParts.add("optionalType ${local.optionalType} \u2192 ${normalizedEntry.optionalType}")
                }

                if (changeParts.isNotEmpty()) {
                    subjectChangingUpdates.add(
                        SubjectChangingUpdate(
                            local = local,
                            normalizedEntry = normalizedEntry,
                            changesDescription = "Roll ${normalizedEntry.roll} (${normalizedEntry.name}): ${changeParts.joinToString(", ")}",
                            nameChanged = nameChanged
                        )
                    )
                    toUpdate.add(local to normalizedEntry)
                } else if (nameChanged) {
                    nameOnlyUpdates.add(local to normalizedEntry)
                    toUpdate.add(local to normalizedEntry)
                }
            }
        }

        val missingLocally = localStudents.filter { it.roll !in fetchedRolls }

        return RosterDiff(
            toInsert = toInsert,
            incompleteInSheet = incompleteInSheet,
            toUpdate = toUpdate,
            missingLocally = missingLocally,
            invalidEntries = invalidEntries,
            nameOnlyUpdates = nameOnlyUpdates,
            subjectChangingUpdates = subjectChangingUpdates,
            invalidRowCount = invalidRowCount
        )
    }
}
