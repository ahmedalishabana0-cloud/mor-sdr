package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY isArchived ASC, updatedAt DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    fun observeProject(id: Long): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getProjectById(id: Long): ProjectEntity?

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    suspend fun getAllProjectsOnce(): List<ProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity): Long

    @Update
    suspend fun updateProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: Long)

    @Query("UPDATE projects SET isArchived = :archived, updatedAt = :timestamp WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean, timestamp: Long = System.currentTimeMillis())
}

@Dao
interface PointDao {
    @Query("SELECT * FROM survey_points WHERE projectId = :projectId ORDER BY id ASC")
    fun observePointsForProject(projectId: Long): Flow<List<SurveyPointEntity>>

    @Query("SELECT * FROM survey_points WHERE projectId = :projectId ORDER BY id ASC")
    suspend fun getPointsForProjectOnce(projectId: Long): List<SurveyPointEntity>

    @Query("SELECT COUNT(*) FROM survey_points WHERE projectId = :projectId")
    fun observePointCount(projectId: Long): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoint(point: SurveyPointEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoints(points: List<SurveyPointEntity>)

    @Update
    suspend fun updatePoint(point: SurveyPointEntity)

    @Delete
    suspend fun deletePoint(point: SurveyPointEntity)

    @Query("DELETE FROM survey_points WHERE id IN (:ids)")
    suspend fun deletePointsByIds(ids: List<Long>)

    @Query("DELETE FROM survey_points WHERE projectId = :projectId")
    suspend fun deleteAllForProject(projectId: Long)
}

@Dao
interface ObservationDao {
    @Query("SELECT * FROM observations WHERE projectId = :projectId ORDER BY timestamp DESC")
    fun observeObservations(projectId: Long): Flow<List<ObservationEntity>>

    @Query("SELECT * FROM observations WHERE projectId = :projectId ORDER BY timestamp DESC")
    suspend fun getObservationsOnce(projectId: Long): List<ObservationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertObservation(observation: ObservationEntity): Long

    @Query("DELETE FROM observations WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BenchmarkDao {
    @Query("SELECT * FROM benchmarks WHERE projectId = :projectId ORDER BY timestamp DESC")
    fun observeBenchmarks(projectId: Long): Flow<List<BenchmarkEntity>>

    @Query("SELECT * FROM benchmarks WHERE projectId = :projectId ORDER BY timestamp DESC")
    suspend fun getBenchmarksOnce(projectId: Long): List<BenchmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBenchmark(benchmark: BenchmarkEntity): Long

    @Query("DELETE FROM benchmarks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface FileHistoryDao {
    @Query("SELECT * FROM file_history WHERE projectId = :projectId ORDER BY timestamp DESC")
    fun observeHistory(projectId: Long): Flow<List<FileHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: FileHistoryEntity): Long
}
