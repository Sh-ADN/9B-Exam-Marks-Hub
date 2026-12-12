package com.abutorab.marks9b.data.local

import android.content.Context
import android.os.Build
import com.abutorab.marks9b.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object ErrorLog {

    private const val LOG_FILE_NAME = "error_log.txt"
    private const val MAX_SIZE_BYTES = 100 * 1024
    private const val TRIM_KEEP_BYTES = 60 * 1024
    private val TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    private val lock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var uncaughtHandlerInstalled = false

    fun init(context: Context) {
        synchronized(lock) {
            appContext = context.applicationContext
            if (!uncaughtHandlerInstalled) {
                uncaughtHandlerInstalled = true
                val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
                Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                    try {
                        val ts = LocalDateTime.now().format(TIMESTAMP_FORMATTER)
                        val trace = stackTraceString(throwable)
                        appendRaw("CRASH $ts ${thread.name}\n$trace\n")
                    } catch (_: Throwable) {
                        // Never block crash propagation
                    } finally {
                        previousHandler?.uncaughtException(thread, throwable)
                    }
                }
            }
        }
    }

    fun log(tag: String, message: String, throwable: Throwable? = null) {
        try {
            val ts = LocalDateTime.now().format(TIMESTAMP_FORMATTER)
            val sb = StringBuilder()
                .append(ts)
                .append(" [")
                .append(tag)
                .append("] ")
                .append(message)
                .append('\n')
            if (throwable != null) {
                sb.append(stackTraceString(throwable))
                if (!sb.endsWith('\n')) {
                    sb.append('\n')
                }
            }
            appendRaw(sb.toString())
        } catch (_: Throwable) {
            // Never throw from logging
        }
    }

    fun read(): String {
        return try {
            synchronized(lock) {
                val file = logFile() ?: return ""
                if (!file.exists()) "" else file.readText(Charsets.UTF_8)
            }
        } catch (_: Throwable) {
            ""
        }
    }

    fun clear() {
        try {
            synchronized(lock) {
                val file = logFile() ?: return
                if (file.exists()) {
                    file.delete()
                }
            }
        } catch (_: Throwable) {
            // Never throw from clearing log
        }
    }

    private fun logFile(): File? {
        val ctx = appContext ?: return null
        return File(ctx.filesDir, LOG_FILE_NAME)
    }

    private fun headerLine(): String =
        "9B Exam Marks Hub v${BuildConfig.VERSION_NAME} | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n"

    private fun appendRaw(entry: String) {
        synchronized(lock) {
            val file = logFile() ?: return
            val isNew = !file.exists() || file.length() == 0L
            if (isNew) {
                file.writeText(headerLine() + entry, Charsets.UTF_8)
            } else {
                file.appendText(entry, Charsets.UTF_8)
            }
            if (file.length() > MAX_SIZE_BYTES) {
                val bytes = file.readBytes()
                if (bytes.size > TRIM_KEEP_BYTES) {
                    val start = bytes.size - TRIM_KEEP_BYTES
                    var lineStart = start
                    while (lineStart < bytes.size && bytes[lineStart] != '\n'.code.toByte()) {
                        lineStart++
                    }
                    val trimmedBytes = if (lineStart + 1 < bytes.size) {
                        bytes.copyOfRange(lineStart + 1, bytes.size)
                    } else {
                        bytes.copyOfRange(start, bytes.size)
                    }
                    file.writeBytes(trimmedBytes)
                }
            }
        }
    }

    private fun stackTraceString(throwable: Throwable): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }
}
