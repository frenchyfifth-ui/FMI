package com.repertoireaudit.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(tableName = "mlc_unmatched")
data class MlcUnmatched(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val titleNormalized: String,
    val artist: String?,
    val isrc: String?,
    val amount: Double = 0.0,
    val importedAt: Long = System.currentTimeMillis()
)
