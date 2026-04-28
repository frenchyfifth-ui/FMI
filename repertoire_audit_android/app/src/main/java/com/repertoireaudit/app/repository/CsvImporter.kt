package com.repertoireaudit.app.repository

import android.content.Context
import android.net.Uri
import com.opencsv.CSVReader
import com.repertoireaudit.app.data.*
import com.repertoireaudit.app.util.DataNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStreamReader

class CsvImporter(private val context: Context) {

    /**
     * Import PRO (BMI/ASCAP) export CSV.
     */
    suspend fun importPro(uri: Uri, db: AppDatabase): Int = withContext(Dispatchers.IO) {
        var count = 0
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            val reader = CSVReader(InputStreamReader(inputStream))
            val headers = reader.readNext() ?: return@use

            val workDao = db.workDao()
            val writerDao = db.writerDao()
            val publisherDao = db.publisherDao()
            val recordingDao = db.recordingDao()

            while (true) {
                val row = reader.readNext() ?: break
                if (row.size < headers.size) continue

                val rowMap = headers.zip(row).toMap()
                val title = rowMap["Title"]?.trim().orEmpty()
                if (title.isBlank()) continue

                val iswc = rowMap["ISWC"]?.trim().takeIf { it.isNotBlank() }
                val sourceWorkId = rowMap["Work ID"]?.trim().takeIf { it.isNotBlank() }
                val titleNorm = DataNormalizer.normalizeTitle(title)

                // Insert work
                val work = Work(
                    title = title,
                    titleNormalized = titleNorm,
                    iswc = iswc,
                    source = "pro",
                    sourceWorkId = sourceWorkId
                )
                val workId = workDao.insert(work)

                // Writer data
                val writerName = rowMap["Writer Name"]?.trim().orEmpty()
                if (writerName.isNotBlank()) {
                    val writerIpi = rowMap["Writer IPI"]?.trim().takeIf { it.isNotBlank() }
                    val writerPro = rowMap["Writer PRO"]?.trim().takeIf { it.isNotBlank() }
                    val writerShare = DataNormalizer.parseFloat(rowMap["Writer Share"])

                    val writer = Writer(
                        workId = workId,
                        name = writerName,
                        nameNormalized = DataNormalizer.normalizeName(writerName),
                        ipi = writerIpi,
                        pro = writerPro,
                        writerShare = writerShare
                    )
                    writerDao.insert(writer)
                }

                // Publisher data
                val pubName = rowMap["Publisher Name"]?.trim().orEmpty()
                if (pubName.isNotBlank()) {
                    val pubIpi = rowMap["Publisher IPI"]?.trim().takeIf { it.isNotBlank() }
                    val pubPro = rowMap["Publisher PRO"]?.trim().takeIf { it.isNotBlank() }
                    val pubShare = DataNormalizer.parseFloat(rowMap["Publisher Share"])

                    val publisher = Publisher(
                        workId = workId,
                        name = pubName,
                        nameNormalized = DataNormalizer.normalizeName(pubName),
                        ipi = pubIpi,
                        pro = pubPro,
                        pubShare = pubShare
                    )
                    publisherDao.insert(publisher)
                }

                // Recording data (if ISRC present)
                val isrc = rowMap["ISRC"]?.trim().orEmpty()
                if (isrc.isNotBlank()) {
                    val artist = rowMap["Artist"]?.trim().orEmpty()
                    val releaseDate = rowMap["Release Date"]?.trim().takeIf { it.isNotBlank() }

                    val recording = Recording(
                        workId = workId,
                        isrc = isrc,
                        artist = artist,
                        artistNormalized = DataNormalizer.normalizeName(artist),
                        releaseDate = releaseDate,
                        source = "pro",
                        sourceReleaseId = null
                    )
                    recordingDao.insert(recording)
                }

                count++
            }
        }
        count
    }

    /**
     * Import MLC export CSV.
     */
    suspend fun importMlc(uri: Uri, db: AppDatabase): Int = withContext(Dispatchers.IO) {
        var count = 0
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            val reader = CSVReader(InputStreamReader(inputStream))
            val headers = reader.readNext() ?: return@use

            val workDao = db.workDao()
            val writerDao = db.writerDao()
            val publisherDao = db.publisherDao()

            while (true) {
                val row = reader.readNext() ?: break
                if (row.size < headers.size) continue

                val rowMap = headers.zip(row).toMap()
                val title = rowMap["Title"]?.trim().orEmpty()
                if (title.isBlank()) continue

                val iswc = rowMap["ISWC"]?.trim().takeIf { it.isNotBlank() }
                val sourceWorkId = rowMap["Work ID"]?.trim().takeIf { it.isNotBlank() }
                val titleNorm = DataNormalizer.normalizeTitle(title)

                // Insert work
                val work = Work(
                    title = title,
                    titleNormalized = titleNorm,
                    iswc = iswc,
                    source = "mlc",
                    sourceWorkId = sourceWorkId
                )
                val workId = workDao.insert(work)

                // Parse writers (semicolon or comma separated)
                val writersStr = rowMap["Writers"]?.trim().orEmpty()
                if (writersStr.isNotBlank()) {
                    val writerList = writersStr.split(Regex("[;,]"))
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                    
                    val sharePerWriter = if (writerList.isNotEmpty()) 100.0 / writerList.size else 0.0

                    writerList.forEach { writerName ->
                        val writer = Writer(
                            workId = workId,
                            name = writerName,
                            nameNormalized = DataNormalizer.normalizeName(writerName),
                            ipi = null,
                            pro = null,
                            writerShare = sharePerWriter
                        )
                        writerDao.insert(writer)
                    }
                }

                // Parse publishers
                val pubsStr = rowMap["Publishers"]?.trim().orEmpty()
                if (pubsStr.isNotBlank()) {
                    val pubList = pubsStr.split(Regex("[;,]"))
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                    
                    val sharePerPub = if (pubList.isNotEmpty()) 100.0 / pubList.size else 0.0

                    pubList.forEach { pubName ->
                        val publisher = Publisher(
                            workId = workId,
                            name = pubName,
                            nameNormalized = DataNormalizer.normalizeName(pubName),
                            ipi = null,
                            pro = null,
                            pubShare = sharePerPub
                        )
                        publisherDao.insert(publisher)
                    }
                }

                count++
            }
        }
        count
    }

    /**
     * Import Distributor (DistroKid, TuneCore, etc.) export CSV.
     */
    suspend fun importDistro(uri: Uri, db: AppDatabase): Int = withContext(Dispatchers.IO) {
        var count = 0
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            val reader = CSVReader(InputStreamReader(inputStream))
            val headers = reader.readNext() ?: return@use

            val workDao = db.workDao()
            val recordingDao = db.recordingDao()

            while (true) {
                val row = reader.readNext() ?: break
                if (row.size < headers.size) continue

                val rowMap = headers.zip(row).toMap()
                val title = rowMap["Title"]?.trim().orEmpty()
                val isrc = rowMap["ISRC"]?.trim().orEmpty()
                val artist = rowMap["Artist"]?.trim().orEmpty()

                if (title.isBlank() || isrc.isBlank()) continue

                val releaseId = rowMap["Release ID"]?.trim().takeIf { it.isNotBlank() }
                val releaseDate = rowMap["Release Date"]?.trim().takeIf { it.isNotBlank() }
                val titleNorm = DataNormalizer.normalizeTitle(title)

                // Check if work already exists
                val existingWork = workDao.findByNormalizedTitleAndSource(titleNorm, "distro")
                val workId = existingWork?.id ?: run {
                    val work = Work(
                        title = title,
                        titleNormalized = titleNorm,
                        iswc = null,
                        source = "distro",
                        sourceWorkId = releaseId
                    )
                    workDao.insert(work)
                }

                // Add recording
                val recording = Recording(
                    workId = workId,
                    isrc = isrc,
                    artist = artist,
                    artistNormalized = DataNormalizer.normalizeName(artist),
                    releaseDate = releaseDate,
                    source = "distro",
                    sourceReleaseId = releaseId
                )
                recordingDao.insert(recording)

                count++
            }
        }
        count
    }

    /**
     * Import MLC unmatched/pending records.
     */
    suspend fun importMlcUnmatched(uri: Uri, db: AppDatabase): Int = withContext(Dispatchers.IO) {
        var count = 0
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            val reader = CSVReader(InputStreamReader(inputStream))
            val headers = reader.readNext() ?: return@use

            val mlcDao = db.mlcUnmatchedDao()

            while (true) {
                val row = reader.readNext() ?: break
                if (row.size < headers.size) continue

                val rowMap = headers.zip(row).toMap()
                val title = rowMap["Title"]?.trim().orEmpty()
                if (title.isBlank()) continue

                val artist = rowMap["Artist"]?.trim().takeIf { it.isNotBlank() }
                val isrc = rowMap["ISRC"]?.trim().takeIf { it.isNotBlank() }
                val amount = DataNormalizer.parseFloat(rowMap["Amount"])

                val unmatched = MlcUnmatched(
                    title = title,
                    titleNormalized = DataNormalizer.normalizeTitle(title),
                    artist = artist,
                    isrc = isrc,
                    amount = amount
                )
                mlcDao.insert(unmatched)
                count++
            }
        }
        count
    }
}
