package com.repertoireaudit.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "recordings",
    foreignKeys = [ForeignKey(
        entity = Work::class,
        parentColumns = ["id"],
        childColumns = ["workId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class Recording(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val workId: Long?,
    val isrc: String,
    val artist: String?,
    val artistNormalized: String?,
    val releaseDate: String?,
    val source: String, // 'distro', 'pro'
    val sourceReleaseId: String?
)
