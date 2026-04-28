package com.repertoireaudit.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkDao {
    @Query("SELECT * FROM works ORDER BY createdAt DESC")
    fun getAllWorks(): Flow<List<Work>>

    @Query("SELECT COUNT(*) FROM works")
    suspend fun getWorkCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(work: Work): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(work: List<Work>)

    @Query("SELECT * FROM works WHERE titleNormalized = :normalizedTitle AND source = :source LIMIT 1")
    suspend fun findByNormalizedTitleAndSource(normalizedTitle: String, source: String): Work?
}

@Dao
interface WriterDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(writer: Writer): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(writers: List<Writer>)

    @Query("SELECT SUM(writerShare) FROM writers WHERE workId = :workId")
    suspend fun getTotalWriterShare(workId: Long): Double?

    @Query("SELECT COUNT(*) FROM writers WHERE workId = :workId")
    suspend fun getWriterCount(workId: Long): Int
}

@Dao
interface PublisherDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(publisher: Publisher): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(publishers: List<Publisher>)

    @Query("SELECT SUM(pubShare) FROM publishers WHERE workId = :workId")
    suspend fun getTotalPublisherShare(workId: Long): Double?

    @Query("SELECT COUNT(*) FROM publishers WHERE workId = :workId")
    suspend fun getPublisherCount(workId: Long): Int
}

@Dao
interface RecordingDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(recording: Recording): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(recordings: List<Recording>)

    @Query("SELECT * FROM recordings WHERE isrc = :isrc LIMIT 1")
    suspend fun findByIsrc(isrc: String): Recording?
}

@Dao
interface MlcUnmatchedDao {
    @Query("SELECT * FROM mlc_unmatched ORDER BY importedAt DESC")
    fun getAllUnmatched(): Flow<List<MlcUnmatched>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(unmatched: MlcUnmatched): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(unmatched: List<MlcUnmatched>)
}

@Dao
interface AuditDao {
    // Writer shares not summing to 100
    @Query("""
        SELECT w.title, SUM(wr.writerShare) as total
        FROM works w
        JOIN writers wr ON wr.workId = w.id
        GROUP BY w.id
        HAVING ABS(total - 100.0) > 0.01
    """)
    suspend fun getWriterShareIssues(): List<Pair<String, Double>>

    // Publisher shares not summing to 100
    @Query("""
        SELECT w.title, SUM(p.pubShare) as total
        FROM works w
        JOIN publishers p ON p.workId = w.id
        GROUP BY w.id
        HAVING ABS(total - 100.0) > 0.01
    """)
    suspend fun getPublisherShareIssues(): List<Pair<String, Double>>

    // Missing publishers
    @Query("""
        SELECT DISTINCT w.title
        FROM works w
        LEFT JOIN publishers p ON p.workId = w.id
        WHERE p.id IS NULL
    """)
    suspend fun getMissingPublishers(): List<String>

    // Missing writers
    @Query("""
        SELECT DISTINCT w.title
        FROM works w
        LEFT JOIN writers wr ON wr.workId = w.id
        WHERE wr.id IS NULL
    """)
    suspend fun getMissingWriters(): List<String>

    // Missing ISRC/recordings
    @Query("""
        SELECT DISTINCT w.title
        FROM works w
        LEFT JOIN recordings r ON r.workId = w.id
        WHERE r.id IS NULL AND w.source IN ('pro', 'mlc')
    """)
    suspend fun getMissingIsrc(): List<String>

    // In PRO but not in MLC (simplified - no cross-matching table yet)
    @Query("""
        SELECT DISTINCT w.title
        FROM works w
        WHERE w.source = 'pro'
        AND NOT EXISTS (
            SELECT 1 FROM works m 
            WHERE m.source = 'mlc' 
            AND LOWER(m.title) = LOWER(w.title)
        )
    """)
    suspend fun getProNotInMlc(): List<String>

    // Distributor releases not linked
    @Query("""
        SELECT DISTINCT r.isrc, r.artist
        FROM recordings r
        JOIN works w ON r.workId = w.id
        WHERE r.source = 'distro'
        AND w.source = 'distro'
        AND NOT EXISTS (
            SELECT 1 FROM works w2 
            WHERE w2.source IN ('pro', 'mlc')
            AND w2.titleNormalized = w.titleNormalized
        )
    """)
    suspend fun getDistroUnlinked(): List<Pair<String, String?>>

    // Multi-writer without publisher
    @Query("""
        SELECT w.title, COUNT(DISTINCT wr.id) as writerCount
        FROM works w
        JOIN writers wr ON wr.workId = w.id
        LEFT JOIN publishers p ON p.workId = w.id
        WHERE p.id IS NULL
        GROUP BY w.id
        HAVING writerCount > 1
    """)
    suspend fun getMultiWriterNoPub(): List<Pair<String, Int>>
}
