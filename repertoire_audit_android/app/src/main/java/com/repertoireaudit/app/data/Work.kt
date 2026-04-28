package com.repertoireaudit.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "works")
data class Work(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val titleNormalized: String,
    val iswc: String?,
    val source: String, // 'pro', 'mlc', 'distro'
    val sourceWorkId: String?,
    val createdAt: Long = System.currentTimeMillis()
)
