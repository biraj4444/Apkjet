package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY lastModifiedAt DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    fun observeById(id: String): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Delete
    suspend fun delete(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SnapshotDao {
    @Query("SELECT * FROM snapshots WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeForProject(projectId: String): Flow<List<SnapshotEntity>>

    @Query("SELECT * FROM snapshots WHERE projectId = :projectId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestForProject(projectId: String): SnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snapshot: SnapshotEntity)

    @Query("DELETE FROM snapshots WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PendingChangeDao {
    @Query("SELECT * FROM pending_changes WHERE projectId = :projectId ORDER BY status ASC, relativePath ASC")
    fun observeForProject(projectId: String): Flow<List<PendingChangeEntity>>

    @Query("SELECT * FROM pending_changes WHERE projectId = :projectId")
    suspend fun getForProject(projectId: String): List<PendingChangeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(changes: List<PendingChangeEntity>)

    @Update
    suspend fun update(change: PendingChangeEntity)

    @Query("UPDATE pending_changes SET resolution = :resolution WHERE projectId = :projectId AND status != 'UNCHANGED'")
    suspend fun updateAllResolutions(projectId: String, resolution: String)

    @Query("DELETE FROM pending_changes WHERE projectId = :projectId")
    suspend fun clearForProject(projectId: String)
}

@Dao
interface BuildRecordDao {
    @Query("SELECT * FROM build_records ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BuildRecordEntity>>

    @Query("SELECT * FROM build_records WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeForProject(projectId: String): Flow<List<BuildRecordEntity>>

    @Query("SELECT * FROM build_records WHERE id = :id")
    suspend fun getById(id: String): BuildRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: BuildRecordEntity)

    @Query("DELETE FROM build_records WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ApkDownloadDao {
    @Query("SELECT * FROM apk_downloads ORDER BY downloadedAt DESC")
    fun observeAll(): Flow<List<ApkDownloadEntity>>

    @Query("SELECT * FROM apk_downloads WHERE projectId = :projectId ORDER BY downloadedAt DESC")
    fun observeForProject(projectId: String): Flow<List<ApkDownloadEntity>>

    @Query("SELECT * FROM apk_downloads")
    suspend fun getAll(): List<ApkDownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(download: ApkDownloadEntity)

    @Query("DELETE FROM apk_downloads WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface TestRecordDao {
    @Query("SELECT * FROM test_records WHERE projectId = :projectId ORDER BY updatedAt DESC")
    fun observeForProject(projectId: String): Flow<List<TestRecordEntity>>

    @Query("SELECT * FROM test_records ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<TestRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: TestRecordEntity)

    @Query("DELETE FROM test_records WHERE id = :id")
    suspend fun deleteById(id: String)
}
