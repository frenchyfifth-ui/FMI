package com.repertoireaudit.app.repository

import com.repertoireaudit.app.data.AppDatabase
import java.text.SimpleDateFormat
import java.util.*

data class AuditResult(
    val criticalWriterShares: List<Pair<String, Double>> = emptyList(),
    val criticalPublisherShares: List<Pair<String, Double>> = emptyList(),
    val criticalMissingPublishers: List<String> = emptyList(),
    val criticalMissingWriters: List<String> = emptyList(),
    val highMissingIsrc: List<String> = emptyList(),
    val highProNotInMlc: List<String> = emptyList(),
    val highDistroUnlinked: List<Pair<String, String?>> = emptyList(),
    val mediumMultiWriterNoPub: List<Pair<String, Int>> = emptyList(),
    val actionOrphanMoney: List<MlcUnmatchedItem> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class MlcUnmatchedItem(
    val title: String,
    val artist: String?,
    val isrc: String?,
    val amount: Double
)

class AuditRunner(private val db: AppDatabase) {

    suspend fun runAudit(): AuditResult {
        val auditDao = db.auditDao()
        val mlcDao = db.mlcUnmatchedDao()

        return AuditResult(
            criticalWriterShares = auditDao.getWriterShareIssues(),
            criticalPublisherShares = auditDao.getPublisherShareIssues(),
            criticalMissingPublishers = auditDao.getMissingPublishers(),
            criticalMissingWriters = auditDao.getMissingWriters(),
            highMissingIsrc = auditDao.getMissingIsrc(),
            highProNotInMlc = auditDao.getProNotInMlc(),
            highDistroUnlinked = auditDao.getDistroUnlinked(),
            mediumMultiWriterNoPub = auditDao.getMultiWriterNoPub(),
            actionOrphanMoney = mlcDao.getAllUnmatched().value?.map { 
                MlcUnmatchedItem(it.title, it.artist, it.isrc, it.amount) 
            } ?: emptyList(),
            timestamp = System.currentTimeMillis()
        )
    }

    fun generateReport(result: AuditResult): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val timestamp = sdf.format(Date(result.timestamp))

        val sb = StringBuilder()
        sb.append("=" .repeat(70)).append("\n")
        sb.append("REPERTOIRE AUDIT REPORT\n")
        sb.append("Generated: $timestamp\n")
        sb.append("=" .repeat(70)).append("\n\n")

        // CRITICAL section
        sb.append("[CRITICAL]\n")
        sb.append("-".repeat(70)).append("\n")

        if (result.criticalWriterShares.isNotEmpty()) {
            sb.append("✗ Writer shares ≠ 100%:\n")
            result.criticalWriterShares.forEach { (title, total) ->
                sb.append("  • \"$title\" → writer share = ${total}% (should be 100%)\n")
            }
            sb.append("\n")
        }

        if (result.criticalPublisherShares.isNotEmpty()) {
            sb.append("✗ Publisher shares ≠ 100%:\n")
            result.criticalPublisherShares.forEach { (title, total) ->
                sb.append("  • \"$title\" → publisher share = ${total}% (should be 100%)\n")
            }
            sb.append("\n")
        }

        if (result.criticalMissingPublishers.isNotEmpty()) {
            sb.append("✗ Missing publishers:\n")
            result.criticalMissingPublishers.forEach { title ->
                sb.append("  • \"$title\" → no publisher listed\n")
            }
            sb.append("\n")
        }

        if (result.criticalMissingWriters.isNotEmpty()) {
            sb.append("✗ Missing writers:\n")
            result.criticalMissingWriters.forEach { title ->
                sb.append("  • \"$title\" → no writer listed\n")
            }
            sb.append("\n")
        }

        // HIGH section
        sb.append("[HIGH]\n")
        sb.append("-".repeat(70)).append("\n")

        if (result.highMissingIsrc.isNotEmpty()) {
            sb.append("⚠ Missing ISRC / recordings:\n")
            result.highMissingIsrc.forEach { title ->
                sb.append("  • \"$title\" → no ISRC linked\n")
            }
            sb.append("\n")
        }

        if (result.highProNotInMlc.isNotEmpty()) {
            sb.append("⚠ In PRO but missing in MLC:\n")
            result.highProNotInMlc.forEach { title ->
                sb.append("  • \"$title\" → registered in PRO, not found in MLC\n")
            }
            sb.append("\n")
        }

        if (result.highDistroUnlinked.isNotEmpty()) {
            sb.append("⚠ Distributor releases not linked to works:\n")
            result.highDistroUnlinked.forEach { (isrc, artist) ->
                sb.append("  • ISRC: $isrc (Artist: ${artist ?: "Unknown"}) → no matching work in PRO/MLC\n")
            }
            sb.append("\n")
        }

        // MEDIUM section
        sb.append("[MEDIUM]\n")
        sb.append("-".repeat(70)).append("\n")

        if (result.mediumMultiWriterNoPub.isNotEmpty()) {
            sb.append("• Multiple writers without publisher:\n")
            result.mediumMultiWriterNoPub.forEach { (title, count) ->
                sb.append("  • \"$title\" → $count writer(s), no publisher listed\n")
            }
            sb.append("\n")
        }

        // ACTION section
        sb.append("[ACTION REQUIRED]\n")
        sb.append("-".repeat(70)).append("\n")

        if (result.actionOrphanMoney.isNotEmpty()) {
            sb.append("💰 Potential orphan money (unmatched MLC records):\n")
            result.actionOrphanMoney.forEach { item ->
                sb.append("  • \"${item.title}\" by ${item.artist ?: "Unknown"} (ISRC: ${item.isrc ?: "N/A"}) → \$${String.format("%.2f", item.amount)} unclaimed\n")
            }
            sb.append("\n")
        }

        // Summary
        val criticalCount = result.criticalWriterShares.size + 
                           result.criticalPublisherShares.size + 
                           result.criticalMissingPublishers.size + 
                           result.criticalMissingWriters.size
        val highCount = result.highMissingIsrc.size + 
                       result.highProNotInMlc.size + 
                       result.highDistroUnlinked.size

        sb.append("=" .repeat(70)).append("\n")
        sb.append("SUMMARY\n")
        sb.append("=" .repeat(70)).append("\n")
        sb.append("Critical: $criticalCount | High: $highCount | Medium: ${result.mediumMultiWriterNoPub.size} | Action: ${result.actionOrphanMoney.size}\n\n")

        if (criticalCount == 0 && highCount == 0) {
            sb.append("🎉 All clear! No critical or high-priority issues found.\n")
        } else {
            sb.append("📋 Recommended actions:\n")
            sb.append("  1. Fix incorrect share percentages to total 100%\n")
            sb.append("  2. Add missing publishers and writers\n")
            sb.append("  3. Link ISRCs to compositions\n")
            sb.append("  4. Register missing works in MLC\n")
            sb.append("  5. Claim orphan money from MLC unmatched records\n")
        }

        sb.append("\n" + "=" .repeat(70)).append("\n")
        sb.append("End of Report\n")

        return sb.toString()
    }

    fun getSummaryCounts(result: AuditResult): Map<String, Int> {
        val criticalCount = result.criticalWriterShares.size + 
                           result.criticalPublisherShares.size + 
                           result.criticalMissingPublishers.size + 
                           result.criticalMissingWriters.size
        val highCount = result.highMissingIsrc.size + 
                       result.highProNotInMlc.size + 
                       result.highDistroUnlinked.size

        return mapOf(
            "critical" to criticalCount,
            "high" to highCount,
            "medium" to result.mediumMultiWriterNoPub.size,
            "action" to result.actionOrphanMoney.size
        )
    }
}
