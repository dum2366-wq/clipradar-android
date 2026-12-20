package com.clipradar.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceMode: String, // YOUTUBE or OFFLINE
    val title: String,
    val sourceUriOrUrl: String,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val selectedAudioTrackIndex: Int = 0,
    val subtitlePath: String? = null,
    val energyCurveJson: String = "[]",
    val sceneBoostJson: String = "[]",
    val avatarConfigJson: String = "{}",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "clips",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class ClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val title: String,
    val startMs: Long,
    val endMs: Long,
    val score: Float = 0f,
    val reason: String = "",
    val hookHeadline: String = "",
    val audioTrackIndex: Int = 0,
    val framingMode: String = FramingMode.CENTER_CROP.name,
    val subtitleStyleJson: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "default_subtitle_style")
data class DefaultStyleEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val styleJson: String,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
