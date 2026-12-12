package com.abutorab.marks9b.data.local.dao

import androidx.room.*
import com.abutorab.marks9b.data.local.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface YearDao {
    @Query("SELECT * FROM years")
    fun getAllYears(): Flow<List<YearEntity>>

    @Query("SELECT * FROM years WHERE id = :yearId")
    fun getYearById(yearId: Int): Flow<YearEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(year: YearEntity)

    @Update
    suspend fun update(year: YearEntity)

    @Query("SELECT * FROM years ORDER BY id ASC")
    suspend fun getAllYearsOnce(): List<YearEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(years: List<YearEntity>)

    @Query("DELETE FROM years")
    suspend fun deleteAll()

    @Delete
    suspend fun delete(year: YearEntity)
}

@Dao
interface TermDao {
    @Query("SELECT * FROM terms WHERE yearId = :yearId")
    fun getTermsForYear(yearId: Int): Flow<List<TermEntity>>

    @Query("SELECT * FROM terms WHERE id = :termId")
    fun getTermById(termId: Int): Flow<TermEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(term: TermEntity): Long

    @Update
    suspend fun update(term: TermEntity)

    @Query("SELECT * FROM terms ORDER BY id ASC")
    suspend fun getAllTermsOnce(): List<TermEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(terms: List<TermEntity>)

    @Delete
    suspend fun delete(term: TermEntity)
}

@Dao
interface StudentDao {
    @Query("SELECT * FROM students WHERE yearId = :yearId ORDER BY roll ASC")
    fun getStudentsForYear(yearId: Int): Flow<List<StudentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(student: StudentEntity)

    @Update
    suspend fun update(student: StudentEntity)

    @Query("SELECT * FROM students ORDER BY id ASC")
    suspend fun getAllStudentsOnce(): List<StudentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(students: List<StudentEntity>)

    @Delete
    suspend fun delete(student: StudentEntity)
}

@Dao
interface SubjectDao {
    @Query("SELECT * FROM subjects WHERE termId = :termId")
    fun getSubjectsForTerm(termId: Int): Flow<List<SubjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(subject: SubjectEntity)

    @Update
    suspend fun update(subject: SubjectEntity)

    @Query("SELECT * FROM subjects ORDER BY id ASC")
    suspend fun getAllSubjectsOnce(): List<SubjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(subjects: List<SubjectEntity>)

    @Delete
    suspend fun delete(subject: SubjectEntity)
}

@Dao
interface MarkDao {
    @Query("SELECT * FROM marks WHERE subjectId = :subjectId")
    fun getMarksForSubject(subjectId: Int): Flow<List<MarkEntity>>

    @Query("SELECT * FROM marks WHERE subjectId IN (SELECT id FROM subjects WHERE termId = :termId)")
    fun getMarksForTerm(termId: Int): Flow<List<MarkEntity>>

    @Query("SELECT * FROM marks WHERE studentId = :studentId")
    suspend fun getMarksForStudentOnce(studentId: Int): List<MarkEntity>

    @Query("SELECT * FROM marks WHERE subjectId = :subjectId")
    suspend fun getMarksForSubjectOnce(subjectId: Int): List<MarkEntity>

    @Query("SELECT * FROM marks WHERE subjectId IN (SELECT id FROM subjects WHERE termId = :termId)")
    suspend fun getMarksForTermOnce(termId: Int): List<MarkEntity>

    @Query("SELECT * FROM marks WHERE subjectId IN (SELECT id FROM subjects WHERE termId IN (SELECT id FROM terms WHERE yearId = :yearId))")
    suspend fun getMarksForYearOnce(yearId: Int): List<MarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMark(mark: MarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMarks(marks: List<MarkEntity>)

    @Query("SELECT * FROM marks ORDER BY id ASC")
    suspend fun getAllMarksOnce(): List<MarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(marks: List<MarkEntity>)

    @Query("UPDATE marks SET isSynced = 1 WHERE id = :id AND mcqMarks IS :mcq AND writtenMarks IS :written AND practicalMarks IS :practical")
    suspend fun markSyncedIfUnchanged(id: Int, mcq: Int?, written: Int?, practical: Int?): Int

    @Query("UPDATE marks SET isSynced = 0 WHERE subjectId IN (SELECT s.id FROM subjects s INNER JOIN terms t ON s.termId = t.id WHERE t.yearId = :yearId)")
    suspend fun markYearAsUnsynced(yearId: Int)
}
