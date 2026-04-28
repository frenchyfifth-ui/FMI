package com.repertoireaudit.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "publishers",
    foreignKeys = [ForeignKey(
        entity = Work::class,
        parentColumns = ["id"],
        childColumns = ["workId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class Publisher(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val workId: Long,
    val name: String,
    val nameNormalized: String,
    val ipi: String?,
    val pro: String?,
    val pubShare: Double = 0.0
)
