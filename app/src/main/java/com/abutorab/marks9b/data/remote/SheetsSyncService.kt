package com.abutorab.marks9b.data.remote

import com.abutorab.marks9b.BuildConfig
import com.abutorab.marks9b.data.local.ErrorLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.OutputStreamWriter

object SheetsSyncService {
    private const val ENDPOINT = "https://script.google.com/macros/s/AKfycbyMJngsMEoQ3pbKFSXrbt994G_5FlQ0Yp2GcXuxI6DkKJrS2OKT3FpxdemulU0tIiZ0uA/exec"

    data class ExportEntry(
        val roll: Int,
        val name: String,
        val values: List<Any>
    )

    suspend fun exportSubjectMarks(
        sheetId: String,
        tabName: String,
        startColumn: Int = 3,
        entries: List<ExportEntry>,
        onChunkDone: (suspend (sent: List<ExportEntry>) -> Unit)? = null,
        onProgress: ((Int, Int) -> Unit)? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        var processedCount = 0
        val totalCount = entries.size
        try {
            val chunks = entries.chunked(25)

            for (chunk in chunks) {
                val url = URL(ENDPOINT)
                val connection = url.openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 20_000
                    connection.readTimeout = 90_000
                    connection.requestMethod = "POST"
                    connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    connection.doOutput = true

                    val entriesArray = JSONArray()
                    chunk.forEach { entry ->
                        val entryObj = JSONObject()
                        entryObj.put("roll", entry.roll)
                        entryObj.put("name", entry.name)
                        val valuesArray = JSONArray()
                        entry.values.forEach { valuesArray.put(it) }
                        entryObj.put("values", valuesArray)
                        entriesArray.put(entryObj)
                    }

                    val requestJson = JSONObject()
                    requestJson.put("secret", BuildConfig.SHEETS_SYNC_SECRET)
                    requestJson.put("spreadsheetId", sheetId)
                    requestJson.put("inputTabName", tabName)
                    requestJson.put("startColumn", startColumn)
                    requestJson.put("entries", entriesArray)

                    OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                        writer.write(requestJson.toString())
                        writer.flush()
                    }

                    val responseCode = connection.responseCode
                    if (responseCode == HttpURLConnection.HTTP_OK || responseCode == HttpURLConnection.HTTP_MOVED_TEMP || responseCode == HttpURLConnection.HTTP_MOVED_PERM) {
                        val inputStream = if (responseCode >= 400) connection.errorStream else connection.inputStream
                        val responseText = inputStream.bufferedReader().use { it.readText() }
                        val responseJson = JSONObject(responseText)

                        if (responseJson.optString("status") == "success") {
                            processedCount += chunk.size
                            withContext(Dispatchers.Main) {
                                onChunkDone?.invoke(chunk)
                                onProgress?.invoke(processedCount, totalCount)
                            }
                        } else {
                            val scriptMessage = responseJson.optString("message", "Unknown error from script")
                            ErrorLog.log("SheetsSync", "export failed tab=$tabName processed=$processedCount/$totalCount: $scriptMessage")
                            return@withContext Result.failure(
                                Exception("Exported $processedCount of $totalCount. Stopped: $scriptMessage")
                            )
                        }
                    } else {
                        ErrorLog.log("SheetsSync", "export failed tab=$tabName processed=$processedCount/$totalCount: HTTP $responseCode")
                        return@withContext Result.failure(
                            Exception("Exported $processedCount of $totalCount. Stopped: HTTP error code: $responseCode")
                        )
                    }
                } finally {
                    connection.disconnect()
                }
            }
            Result.success(processedCount)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
            ErrorLog.log("SheetsSync", "export exception tab=$tabName processed=$processedCount/$totalCount: $reason", e)
            Result.failure(Exception("Exported $processedCount of $totalCount. Stopped: $reason", e))
        }
    }

    data class InvalidCell(
        val componentIndex: Int,
        val raw: String
    )

    data class ImportEntry(
        val roll: Int,
        val name: String,
        val values: List<Int?>,
        val invalid: List<InvalidCell> = emptyList()
    )

    suspend fun importSubjectMarks(sheetId: String, tabName: String, startColumn: Int = 3, componentCount: Int): Result<List<ImportEntry>> = withContext(Dispatchers.IO) {
        try {
            val url = URL(ENDPOINT)
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 20_000
            connection.readTimeout = 90_000
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connection.doOutput = true

            val requestJson = JSONObject()
            requestJson.put("secret", BuildConfig.SHEETS_SYNC_SECRET)
            requestJson.put("action", "read")
            requestJson.put("spreadsheetId", sheetId)
            requestJson.put("inputTabName", tabName)
            requestJson.put("startColumn", startColumn)
            requestJson.put("componentCount", componentCount)

            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(requestJson.toString())
                writer.flush()
            }

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK || responseCode == HttpURLConnection.HTTP_MOVED_TEMP || responseCode == HttpURLConnection.HTTP_MOVED_PERM) {
                val inputStream = if (responseCode >= 400) connection.errorStream else connection.inputStream
                val responseText = inputStream.bufferedReader().use { it.readText() }
                val responseJson = JSONObject(responseText)

                if (responseJson.optString("status") == "success") {
                    val entriesArray = responseJson.optJSONArray("entries") ?: JSONArray()
                    val importEntries = mutableListOf<ImportEntry>()
                    for (i in 0 until entriesArray.length()) {
                        val entryObj = entriesArray.getJSONObject(i)
                        val roll = entryObj.optInt("roll")
                        val name = entryObj.optString("name")
                        val valuesArray = entryObj.optJSONArray("values") ?: JSONArray()
                        val values = mutableListOf<Int?>()
                        val invalid = mutableListOf<InvalidCell>()
                        for (j in 0 until valuesArray.length()) {
                            if (valuesArray.isNull(j)) {
                                values.add(null)
                            } else {
                                when (val cell = valuesArray.opt(j)) {
                                    is Int -> values.add(cell)
                                    is Long -> {
                                        if (cell in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) {
                                            values.add(cell.toInt())
                                        } else {
                                            values.add(null)
                                            invalid.add(InvalidCell(j, cell.toString()))
                                        }
                                    }
                                    is Number -> {
                                        val d = cell.toDouble()
                                        if (d.isFinite() && d % 1.0 == 0.0 && d >= Int.MIN_VALUE.toDouble() && d <= Int.MAX_VALUE.toDouble()) {
                                            values.add(d.toInt())
                                        } else {
                                            values.add(null)
                                            invalid.add(InvalidCell(j, cell.toString()))
                                        }
                                    }
                                    is String -> {
                                        val trimmed = cell.trim()
                                        val parsed = if (trimmed.isNotEmpty() && trimmed.all { it in '0'..'9' }) {
                                            trimmed.toIntOrNull()
                                        } else {
                                            null
                                        }
                                        if (parsed != null) {
                                            values.add(parsed)
                                        } else {
                                            values.add(null)
                                            invalid.add(InvalidCell(j, cell))
                                        }
                                    }
                                    else -> {
                                        values.add(null)
                                        invalid.add(InvalidCell(j, cell?.toString() ?: ""))
                                    }
                                }
                            }
                        }
                        importEntries.add(ImportEntry(roll, name, values, invalid))
                    }
                    Result.success(importEntries)
                } else {
                    val scriptMessage = responseJson.optString("message", "Unknown error from script")
                    ErrorLog.log("SheetsSync", "import failed tab=$tabName: $scriptMessage")
                    Result.failure(Exception(scriptMessage))
                }
            } else {
                ErrorLog.log("SheetsSync", "import failed tab=$tabName: HTTP $responseCode")
                Result.failure(Exception("HTTP error code: $responseCode"))
            }
        } catch (e: Exception) {
            ErrorLog.log("SheetsSync", "import exception tab=$tabName: ${e.message ?: e::class.java.simpleName}", e)
            Result.failure(e)
        }
    }

    data class RosterEntry(
        val roll: Int,
        val name: String,
        val religion: String,
        val group: String,
        val optionalType: String
    )

    suspend fun fetchRoster(sheetId: String): Result<List<RosterEntry>> = withContext(Dispatchers.IO) {
        try {
            val url = URL(ENDPOINT)
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 20_000
            connection.readTimeout = 90_000
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connection.doOutput = true

            val requestJson = JSONObject()
            requestJson.put("secret", BuildConfig.SHEETS_SYNC_SECRET)
            requestJson.put("action", "read_roster")
            requestJson.put("spreadsheetId", sheetId)

            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(requestJson.toString())
                writer.flush()
            }

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK || responseCode == HttpURLConnection.HTTP_MOVED_TEMP || responseCode == HttpURLConnection.HTTP_MOVED_PERM) {
                val inputStream = if (responseCode >= 400) connection.errorStream else connection.inputStream
                val responseText = inputStream.bufferedReader().use { it.readText() }
                val responseJson = JSONObject(responseText)

                if (responseJson.optString("status") == "success") {
                    val studentsArray = responseJson.optJSONArray("students") ?: JSONArray()
                    val roster = mutableListOf<RosterEntry>()
                    for (i in 0 until studentsArray.length()) {
                        val obj = studentsArray.getJSONObject(i)
                        roster.add(
                            RosterEntry(
                                roll = obj.optInt("roll"),
                                name = obj.optString("name"),
                                religion = obj.optString("religion"),
                                group = obj.optString("group"),
                                optionalType = obj.optString("optionalType")
                            )
                        )
                    }
                    Result.success(roster)
                } else {
                    val scriptMessage = responseJson.optString("message", "Unknown error from script")
                    ErrorLog.log("SheetsSync", "roster failed tab=Tabulation_Sheet: $scriptMessage")
                    Result.failure(Exception(scriptMessage))
                }
            } else {
                ErrorLog.log("SheetsSync", "roster failed tab=Tabulation_Sheet: HTTP $responseCode")
                Result.failure(Exception("HTTP error code: $responseCode"))
            }
        } catch (e: Exception) {
            ErrorLog.log("SheetsSync", "roster exception tab=Tabulation_Sheet: ${e.message ?: e::class.java.simpleName}", e)
            Result.failure(e)
        }
    }

    data class SheetInfo(
        val title: String,
        val tabs: List<String>
    )

    suspend fun checkSheet(sheetId: String): Result<SheetInfo> = withContext(Dispatchers.IO) {
        try {
            val url = URL(ENDPOINT)
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 20_000
                connection.readTimeout = 90_000
                connection.requestMethod = "POST"
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connection.doOutput = true

                val requestJson = JSONObject()
                requestJson.put("secret", BuildConfig.SHEETS_SYNC_SECRET)
                requestJson.put("action", "check")
                requestJson.put("spreadsheetId", sheetId)

                OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                    writer.write(requestJson.toString())
                    writer.flush()
                }

                val responseCode = connection.responseCode
                if (responseCode == HttpURLConnection.HTTP_OK || responseCode == HttpURLConnection.HTTP_MOVED_TEMP || responseCode == HttpURLConnection.HTTP_MOVED_PERM) {
                    val inputStream = if (responseCode >= 400) connection.errorStream else connection.inputStream
                    val responseText = inputStream.bufferedReader().use { it.readText() }
                    val responseJson = JSONObject(responseText)

                    if (responseJson.optString("status") == "success") {
                        val title = responseJson.optString("title")
                        val tabsArray = responseJson.optJSONArray("tabs") ?: JSONArray()
                        val tabs = List(tabsArray.length()) { index -> tabsArray.optString(index) }
                        Result.success(SheetInfo(title = title, tabs = tabs))
                    } else {
                        val scriptMessage = responseJson.optString("message", "Unknown error from script")
                        ErrorLog.log("SheetsSync", "checkSheet failed: $scriptMessage")
                        Result.failure(Exception(scriptMessage))
                    }
                } else {
                    ErrorLog.log("SheetsSync", "checkSheet failed: HTTP $responseCode")
                    Result.failure(Exception("HTTP error code: $responseCode"))
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            ErrorLog.log("SheetsSync", "checkSheet exception: ${e.message ?: e::class.java.simpleName}", e)
            Result.failure(e)
        }
    }
}
