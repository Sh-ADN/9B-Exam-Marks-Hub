package com.abutorab.marks9b.data.local

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.abutorab.marks9b.BuildConfig
import com.abutorab.marks9b.data.local.entity.*
import com.abutorab.marks9b.data.local.dao.*

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File

/**
 * RULE: Any change to an @Entity (new, removed or renamed column or table)
 * MUST increase `version` by 1 AND add a Migration(old, new) written in SQL to
 * addMigrations(). NEVER use fallbackToDestructiveMigration: it deletes every
 * mark on the phone during an update.
 */
@Database(
    entities = [YearEntity::class, TermEntity::class, StudentEntity::class, SubjectEntity::class, MarkEntity::class],
    version = 7,
    exportSchema = false
)
abstract class MarksDatabase : RoomDatabase() {

    abstract fun yearDao(): YearDao
    abstract fun termDao(): TermDao
    abstract fun studentDao(): StudentDao
    abstract fun subjectDao(): SubjectDao
    abstract fun markDao(): MarkDao

    companion object {
        @Volatile
        private var INSTANCE: MarksDatabase? = null

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE marks ADD COLUMN isSynced INTEGER NOT NULL DEFAULT 1")
            }
        }

        private const val DB_NAME = "marks_database"
        private const val SAFETY_PREFS_NAME = "db_safety_prefs"
        private const val KEY_LAST_VERSION_CODE = "last_seen_version_code"
        private const val KEY_LAST_SAFETY_ERROR = "last_safety_copy_error"
        private const val DB_SAFETY_DIR = "db_safety"
        private const val MAX_SAFETY_FOLDERS = 3

        fun getLastSafetyCopyError(context: Context): String? {
            return context.applicationContext
                .getSharedPreferences(SAFETY_PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LAST_SAFETY_ERROR, null)
        }

        private fun copyDatabaseBeforeUpdateIfNeeded(appContext: Context) {
            val prefs = appContext.getSharedPreferences(SAFETY_PREFS_NAME, Context.MODE_PRIVATE)
            val currentVersionCode = BuildConfig.VERSION_CODE
            val hasStoredVersion = prefs.contains(KEY_LAST_VERSION_CODE)
            val lastSeenVersionCode = if (hasStoredVersion) prefs.getInt(KEY_LAST_VERSION_CODE, 0) else 0
            val dbFile = appContext.getDatabasePath(DB_NAME)

            if (lastSeenVersionCode != currentVersionCode && dbFile.exists()) {
                val safetyRoot = File(appContext.filesDir, DB_SAFETY_DIR)
                val destDir = File(safetyRoot, "v$lastSeenVersionCode")
                try {
                    if (!destDir.exists() && !destDir.mkdirs()) {
                        throw IllegalStateException("Could not create emergency copy folder.")
                    }
                    val dbDir = dbFile.parentFile
                    val fileNames = listOf(DB_NAME, "$DB_NAME-wal", "$DB_NAME-shm")
                    var copiedAny = false
                    for (name in fileNames) {
                        val src = File(dbDir, name)
                        if (src.exists() && src.isFile) {
                            src.copyTo(File(destDir, name), overwrite = true)
                            copiedAny = true
                        }
                    }
                    if (!copiedAny) {
                        throw IllegalStateException("No database files were copied.")
                    }
                    destDir.setLastModified(System.currentTimeMillis())
                    val folders = safetyRoot.listFiles { f -> f.isDirectory }
                        ?.sortedWith(
                            compareByDescending<File> { it.absolutePath == destDir.absolutePath }
                                .thenByDescending { it.lastModified() }
                                .thenByDescending { it.name.removePrefix("v").toIntOrNull() ?: Int.MIN_VALUE }
                        ) ?: emptyList()
                    folders.drop(MAX_SAFETY_FOLDERS).forEach { oldFolder ->
                        runCatching { oldFolder.deleteRecursively() }
                    }
                    prefs.edit().remove(KEY_LAST_SAFETY_ERROR).commit()
                } catch (e: Exception) {
                    val errorMsg = e.message ?: "Unknown error saving emergency database copy"
                    Log.e("MarksDatabase", "Emergency database copy failed: $errorMsg", e)
                    prefs.edit().putString(KEY_LAST_SAFETY_ERROR, errorMsg).commit()
                }
            }

            if (lastSeenVersionCode != currentVersionCode || !hasStoredVersion) {
                prefs.edit().putInt(KEY_LAST_VERSION_CODE, currentVersionCode).commit()
            }
        }

        fun getDatabase(context: Context): MarksDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val appContext = context.applicationContext
                    copyDatabaseBeforeUpdateIfNeeded(appContext)
                    val instance = Room.databaseBuilder(
                        appContext,
                        MarksDatabase::class.java,
                        DB_NAME
                    )
                    .addMigrations(MIGRATION_6_7)
                    .build()
                    INSTANCE = instance
                    instance
                }
            }
        }
    }
}
