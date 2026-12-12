package com.abutorab.marks9b

import com.abutorab.marks9b.data.local.BackupRetentionEntry
import com.abutorab.marks9b.data.local.selectAutoBackupsToDelete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class BackupRetentionTest {

    private val utc: ZoneId = ZoneId.of("UTC")

    private fun ts(day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun twelveOrFewerNothingDeleted() {
        val entries = (0 until 12).map { i ->
            BackupRetentionEntry("f$i", ts(10, 10, i), "before-delete")
        }
        val deleted = selectAutoBackupsToDelete(
            entries = entries,
            newestKeepCount = 12,
            protectedDays = 7,
            zone = utc,
            protectedFileName = null
        )
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun burstDoesNotEvictImportantBackups() {
        val entries = buildList {
            for (i in 0 until 30) {
                add(BackupRetentionEntry("bd$i", ts(10, 10, i), "before-delete"))
            }
            add(BackupRetentionEntry("daily5", ts(5, 9, 0), "daily"))
            add(BackupRetentionEntry("imp5", ts(5, 10, 0), "before-import"))
            add(BackupRetentionEntry("ros4", ts(4, 8, 0), "before-roster-sync"))
        }
        val deleted = selectAutoBackupsToDelete(
            entries = entries,
            newestKeepCount = 12,
            protectedDays = 7,
            zone = utc,
            protectedFileName = null
        )
        val expected = (1..17).map { "bd$it" }.toSet()
        assertEquals(17, deleted.size)
        assertEquals(expected, deleted)
    }

    @Test
    fun protectedFileIsNeverDeleted() {
        val entries = (0 until 30).map { i ->
            BackupRetentionEntry("bd$i", ts(10, 10, i), "before-delete")
        }
        val deleted = selectAutoBackupsToDelete(
            entries = entries,
            newestKeepCount = 12,
            protectedDays = 7,
            zone = utc,
            protectedFileName = "bd5"
        )
        assertFalse("bd5" in deleted)
        assertEquals(16, deleted.size)
    }

    @Test
    fun oneProtectedBackupPerDay() {
        val entries = (0 until 10).map { i ->
            BackupRetentionEntry("d$i", ts(1 + i, 9, 0), "daily")
        }
        val deleted = selectAutoBackupsToDelete(
            entries = entries,
            newestKeepCount = 3,
            protectedDays = 7,
            zone = utc,
            protectedFileName = null
        )
        assertEquals(setOf("d0", "d1", "d2"), deleted)
    }

    @Test
    fun unknownReasonTakesNoPartInRuleC() {
        val entries = (0 until 15).map { i ->
            BackupRetentionEntry("u$i", ts(10, 10, i), null)
        }
        val deleted = selectAutoBackupsToDelete(
            entries = entries,
            newestKeepCount = 12,
            protectedDays = 7,
            zone = utc,
            protectedFileName = null
        )
        assertEquals(setOf("u1", "u2"), deleted)
    }
}
