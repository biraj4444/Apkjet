package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val slug: String,
    val localPath: String,
    val projectType: String = ProjectType.UNKNOWN.name,
    val detectedLanguage: String = "Unknown",
    val buildSystem: String = "Unknown",
    val packageName: String = "",
    val versionName: String = "1.0.0",
    val versionCode: Int = 1,
    val compileSdk: Int = 36,
    val targetSdk: Int = 36,
    val minSdk: Int = 24,
    val githubOwner: String = "",
    val githubRepo: String = "",
    val githubBranch: String = "main",
    val aiSourceTag: String = AiSourceTag.MANUAL.name,
    val hasWorkflowFile: Boolean = false,
    val lastBuildStatus: String = BuildStatus.IDLE.name,
    val lastBuildId: String? = null,
    val lastSyncedSha: String = "",
    val pendingChangesCount: Int = 0,
    val fileCount: Int = 0,
    val totalBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val lastModifiedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "snapshots",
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
data class SnapshotEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val label: String,
    val sourceTag: String,
    val zipFilePath: String,
    val manifestJson: String,
    val fileCount: Int,
    val totalBytes: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "pending_changes",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId"), Index("sessionId")]
)
data class PendingChangeEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val sessionId: String,
    val sourceTag: String,
    val relativePath: String,
    val oldRelativePath: String? = null,
    val status: String,
    val resolution: String = DiffResolution.PENDING.name,
    val oldSizeBytes: Long = 0L,
    val newSizeBytes: Long = 0L,
    val oldHash: String = "",
    val newHash: String = "",
    val addedLines: Int = 0,
    val removedLines: Int = 0,
    val stagedFilePath: String? = null,
    val unifiedDiffPreview: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "build_records",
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
data class BuildRecordEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectName: String,
    val repository: String,
    val branch: String,
    val commitSha: String,
    val buildType: String,
    val gradleTask: String,
    val sdkVersion: Int,
    val workflowRunId: Long = 0L,
    val workflowName: String = "APKJet Build",
    val status: String = BuildStatus.QUEUED.name,
    val startTime: Long = System.currentTimeMillis(),
    val durationMs: Long = 0L,
    val apkFileName: String = "",
    val apkSizeBytes: Long = 0L,
    val artifactId: Long = 0L,
    val artifactDownloadUrl: String = "",
    val htmlRunUrl: String = "",
    val failedStep: String = "",
    val logSummary: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "apk_downloads",
    indices = [Index("projectId")]
)
data class ApkDownloadEntity(
    @PrimaryKey val id: String,
    val projectId: String?,
    val buildRecordId: String?,
    val projectName: String,
    val fileName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val buildType: String,
    val fileSizeBytes: Long,
    val localFilePath: String,
    val signingInfo: String = "Unknown",
    val downloadedAt: Long = System.currentTimeMillis(),
    val installedState: String = InstallState.NOT_INSTALLED.name,
    val installError: String = ""
)

@Entity(
    tableName = "test_records",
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
data class TestRecordEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val apkDownloadId: String? = null,
    val versionName: String,
    val status: String = TestStatus.NOT_TESTED.name,
    val notes: String = "",
    val bugTitle: String = "",
    val bugDescription: String = "",
    val crashLog: String = "",
    val screenshotUrisJson: String = "[]",
    val followUpAiSource: String = AiSourceTag.CLAUDE_AI.name,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
