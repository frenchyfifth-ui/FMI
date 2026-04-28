package com.repertoireaudit.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.repertoireaudit.app.data.AppDatabase
import com.repertoireaudit.app.repository.AuditRunner
import com.repertoireaudit.app.repository.CsvImporter
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase
    private lateinit var csvImporter: CsvImporter
    private lateinit var auditRunner: AuditRunner

    // UI references
    private lateinit var tvWorksCount: TextView
    private lateinit var tvLastAudit: TextView
    private lateinit var tvCriticalCount: TextView
    private lateinit var tvHighCount: TextView
    private lateinit var tvMediumCount: TextView
    private lateinit var tvActionCount: TextView
    private lateinit var tvReportContent: TextView
    private lateinit var progressIndicator: CircularProgressIndicator

    private var lastAuditResult: String? = null
    private var lastAuditTimestamp: Long = 0

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            showFilePicker()
        } else {
            Toast.makeText(this, R.string.permission_required, Toast.LENGTH_LONG).show()
        }
    }

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { handleFileImport(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize database and repositories
        db = AppDatabase.getDatabase(this)
        csvImporter = CsvImporter(this)
        auditRunner = AuditRunner(db)

        // Bind UI elements
        bindViews()

        // Setup click listeners
        setupClickListeners()

        // Load initial state
        loadInitialState()
    }

    private fun bindViews() {
        tvWorksCount = findViewById(R.id.tvWorksCount)
        tvLastAudit = findViewById(R.id.tvLastAudit)
        tvCriticalCount = findViewById(R.id.tvCriticalCount)
        tvHighCount = findViewById(R.id.tvHighCount)
        tvMediumCount = findViewById(R.id.tvMediumCount)
        tvActionCount = findViewById(R.id.tvActionCount)
        tvReportContent = findViewById(R.id.tvReportContent)
        progressIndicator = findViewById(R.id.progressIndicator)
    }

    private fun setupClickListeners() {
        findViewById<MaterialButton>(R.id.btnImportPro).setOnClickListener {
            checkPermissionAndPickFile("PRO")
        }

        findViewById<MaterialButton>(R.id.btnImportMlc).setOnClickListener {
            checkPermissionAndPickFile("MLC")
        }

        findViewById<MaterialButton>(R.id.btnImportDistro).setOnClickListener {
            checkPermissionAndPickFile("Distributor")
        }

        findViewById<MaterialButton>(R.id.btnRunAudit).setOnClickListener {
            runAudit()
        }

        findViewById<MaterialButton>(R.id.btnExportReport).setOnClickListener {
            exportReport()
        }
    }

    private fun checkPermissionAndPickFile(sourceType: String) {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                // Android 13+ doesn't need storage permission for scoped storage
                filePickerLauncher.launch("text/comma-separated-values")
            }
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED -> {
                filePickerLauncher.launch("text/comma-separated-values")
            }
            else -> {
                requestPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
    }

    private fun showFilePicker() {
        filePickerLauncher.launch("text/comma-separated-values")
    }

    private fun handleFileImport(uri: Uri) {
        showProgress(true)
        
        lifecycleScope.launch {
            try {
                val count = when {
                    // Determine source type from URI or let user specify
                    // For simplicity, we'll try all importers and use the one that succeeds
                    else -> {
                        // Try PRO format first, then MLC, then Distro
                        val proCount = tryImportPro(uri)
                        if (proCount > 0) {
                            proCount
                        } else {
                            val mlcCount = tryImportMlc(uri)
                            if (mlcCount > 0) mlcCount else tryImportDistro(uri)
                        }
                    }
                }

                if (count > 0) {
                    Toast.makeText(
                        this@MainActivity,
                        "Imported $count records",
                        Toast.LENGTH_SHORT
                    ).show()
                    loadInitialState()
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        "No records imported. Check CSV format.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Import failed: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                showProgress(false)
            }
        }
    }

    private suspend fun tryImportPro(uri: Uri): Int {
        return try {
            csvImporter.importPro(uri, db)
        } catch (e: Exception) {
            0
        }
    }

    private suspend fun tryImportMlc(uri: Uri): Int {
        return try {
            csvImporter.importMlc(uri, db)
        } catch (e: Exception) {
            0
        }
    }

    private suspend fun tryImportDistro(uri: Uri): Int {
        return try {
            csvImporter.importDistro(uri, db)
        } catch (e: Exception) {
            0
        }
    }

    private fun runAudit() {
        showProgress(true)

        lifecycleScope.launch {
            try {
                val result = auditRunner.runAudit()
                lastAuditResult = auditRunner.generateReport(result)
                lastAuditTimestamp = result.timestamp

                // Update UI with counts
                val counts = auditRunner.getSummaryCounts(result)
                tvCriticalCount.text = counts["critical"].toString()
                tvHighCount.text = counts["high"].toString()
                tvMediumCount.text = counts["medium"].toString()
                tvActionCount.text = counts["action"].toString()

                // Show report preview
                tvReportContent.text = lastAuditResult

                // Update last audit timestamp
                val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                tvLastAudit.text = getString(R.string.last_audit, sdf.format(Date(lastAuditTimestamp)))

                Toast.makeText(this@MainActivity, R.string.audit_complete, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Audit failed: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                showProgress(false)
            }
        }
    }

    private fun exportReport() {
        val reportContent = lastAuditResult ?: run {
            Toast.makeText(this, "No report to export. Run an audit first.", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            // Create report file
            val reportsDir = File(getExternalFilesDir(null), "Reports")
            if (!reportsDir.exists()) {
                reportsDir.mkdirs()
            }

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val reportFile = File(reportsDir, "RepertoireAudit_$timestamp.txt")

            reportFile.writeText(reportContent)

            // Share the file
            val uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                reportFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            startActivity(Intent.createChooser(shareIntent, "Share Audit Report"))
        } catch (e: Exception) {
            Toast.makeText(this, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadInitialState() {
        lifecycleScope.launch {
            try {
                val workCount = db.workDao().getWorkCount()
                tvWorksCount.text = getString(R.string.works_count, workCount)

                // Keep existing last audit timestamp if available
                if (lastAuditTimestamp == 0L) {
                    tvLastAudit.text = getString(R.string.last_audit, "Never")
                }
            } catch (e: Exception) {
                // Ignore errors
            }
        }
    }

    private fun showProgress(show: Boolean) {
        progressIndicator.visibility = if (show) View.VISIBLE else View.GONE
    }
}
