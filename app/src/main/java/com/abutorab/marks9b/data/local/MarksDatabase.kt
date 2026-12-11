package com.abutorab.marks9b.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.abutorab.marks9b.data.local.entity.*
import com.abutorab.marks9b.data.local.dao.*

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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

        fun getDatabase(context: Context): MarksDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MarksDatabase::class.java,
                    "marks_database"
                )
                .addMigrations(MIGRATION_6_7)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
