package com.example.engine

import android.content.Context
import com.example.data.SnapshotEntity
import java.io.File
import java.io.FileInputStream
import java.util.UUID

/**
 * Manages real ZIP recovery snapshots on device so users can roll back changes
 * before or after importing AI-generated modifications.
 */
class SnapshotManager(private val context: Context) {
    private val snapshotsRoot = File(context.filesDir, "snapshots").apply { mkdirs() }

    fun createSnapshot(
        projectId: String,
        projectDir: File,
        label: String,
        sourceTag: String
    ): SnapshotEntity {
        val id = UUID.randomUUID().toString()
        val projectSnapDir = File(snapshotsRoot, projectId).apply { mkdirs() }
        val zipFile = File(projectSnapDir, "${id}.zip")
        val manifestEntries = FileDiffEngine.buildManifest(projectDir)
        val (fileCount, totalBytes) = ZipSecurityExtractor.zipDirectory(projectDir, zipFile)

        return SnapshotEntity(
            id = id,
            projectId = projectId,
            label = label,
            sourceTag = sourceTag,
            zipFilePath = zipFile.absolutePath,
            manifestJson = FileDiffEngine.serializeManifest(manifestEntries),
            fileCount = fileCount,
            totalBytes = totalBytes
        )
    }

    fun restoreSnapshot(snapshot: SnapshotEntity, projectDir: File) {
        val zipFile = File(snapshot.zipFilePath)
        if (!zipFile.exists()) {
            throw IllegalStateException("Snapshot archive missing on device.")
        }
        FileInputStream(zipFile).use { fis ->
            ZipSecurityExtractor.extractSafely(fis, projectDir, stripCommonRoot = false)
        }
    }

    fun deleteSnapshotFile(snapshot: SnapshotEntity) {
        runCatching { File(snapshot.zipFilePath).delete() }
    }
}
