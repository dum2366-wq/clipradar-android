package com.clipradar.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipRadarDao {

    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE sourceUriOrUrl = :uriOrUrl LIMIT 1")
    suspend fun findProjectBySource(uriOrUrl: String): ProjectEntity?

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: Long): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity): Long

    @Update
    suspend fun updateProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProject(id: Long)

    @Query("SELECT * FROM clips WHERE projectId = :projectId ORDER BY score DESC, startMs ASC")
    fun observeClipsForProject(projectId: Long): Flow<List<ClipEntity>>

    @Query("SELECT * FROM clips WHERE projectId = :projectId ORDER BY score DESC, startMs ASC")
    suspend fun getClipsForProject(projectId: Long): List<ClipEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClip(clip: ClipEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClips(clips: List<ClipEntity>)

    @Update
    suspend fun updateClip(clip: ClipEntity)

    @Query("DELETE FROM clips WHERE projectId = :projectId")
    suspend fun deleteClipsForProject(projectId: Long)

    @Query("SELECT * FROM default_subtitle_style WHERE id = 1 LIMIT 1")
    suspend fun getDefaultStyle(): DefaultStyleEntity?

    @Query("SELECT * FROM default_subtitle_style WHERE id = 1 LIMIT 1")
    fun observeDefaultStyle(): Flow<DefaultStyleEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDefaultStyle(entity: DefaultStyleEntity)
}
