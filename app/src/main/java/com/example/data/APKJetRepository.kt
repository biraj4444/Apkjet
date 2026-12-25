package com.example.data

import android.content.Context
import android.net.Uri
import com.example.androidbridge.ApkBridge
import com.example.engine.FileDiffEngine
import com.example.engine.ProjectDetector
import com.example.engine.SnapshotManager
import com.example.engine.WorkflowAdapterGenerator
import com.example.engine.ZipSecurityExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Central repository bridging Room persistence, local project storage,
 * safe ZIP extraction, SHA-256 diff/merge, snapshots, and APK download files.
 */
class APKJetRepository(
    private val context: Context,
    private val db: APKJetDatabase
) {
    val projectsRoot = File(context.filesDir, "projects").apply { mkdirs() }
    val stagingRoot = File(context.filesDir, "staging").apply { mkdirs() }
    val apksRoot = File(context.filesDir, "apks").apply { mkdirs() }
    val exportsRoot = File(context.filesDir, "exports").apply { mkdirs() }
    val snapshotManager = SnapshotManager(context)

    val allProjects: Flow<List<ProjectEntity>> = db.projectDao().observeAll()
    val allBuilds: Flow<List<BuildRecordEntity>> = db.buildRecordDao().observeAll()
    val allDownloads: Flow<List<ApkDownloadEntity>> = db.apkDownloadDao().observeAll()
    val allTests: Flow<List<TestRecordEntity>> = db.testRecordDao().observeAll()

    fun observeProject(id: String): Flow<ProjectEntity?> = db.projectDao().observeById(id)
    fun observeSnapshots(projectId: String): Flow<List<SnapshotEntity>> = db.snapshotDao().observeForProject(projectId)
    fun observePendingChanges(projectId: String): Flow<List<PendingChangeEntity>> = db.pendingChangeDao().observeForProject(projectId)
    fun observeProjectBuilds(projectId: String): Flow<List<BuildRecordEntity>> = db.buildRecordDao().observeForProject(projectId)
    fun observeProjectTests(projectId: String): Flow<List<TestRecordEntity>> = db.testRecordDao().observeForProject(projectId)

    suspend fun getProjectById(id: String): ProjectEntity? = db.projectDao().getById(id)
    suspend fun updateProject(project: ProjectEntity) = db.projectDao().upsert(project)
    suspend fun saveBuildRecord(record: BuildRecordEntity) = db.buildRecordDao().upsert(record)
    suspend fun deleteBuildRecord(id: String) = db.buildRecordDao().deleteById(id)
    suspend fun saveTestRecord(record: TestRecordEntity) = db.testRecordDao().upsert(record)
    suspend fun deleteTestRecord(id: String) = db.testRecordDao().deleteById(id)

    suspend fun createBlankProject(
        name: String,
        projectType: ProjectType,
        packageName: String,
        compileSdk: Int,
        targetSdk: Int,
        minSdk: Int,
        aiSource: AiSourceTag
    ): ProjectEntity = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val slug = sanitizeSlug(name)
        val projectDir = File(projectsRoot, id).apply { mkdirs() }
        val cleanPkg = packageName.ifBlank { "com.apkjet.${slug.replace("-", "")}" }

        // Seed minimal valid project skeleton appropriate for the chosen project type
        when (projectType) {
            ProjectType.ANDROID_KOTLIN, ProjectType.ANDROID_JAVA -> {
                File(projectDir, "app/src/main/java").mkdirs()
                File(projectDir, "settings.gradle.kts").writeText("rootProject.name = \"$name\"\ninclude(\":app\")\n")
                File(projectDir, "app/build.gradle.kts").writeText(
                    """
                    plugins {
                        id("com.android.application")
                    }
                    android {
                        namespace = "$cleanPkg"
                        compileSdk = $compileSdk
                        defaultConfig {
                            applicationId = "$cleanPkg"
                            minSdk = $minSdk
                            targetSdk = $targetSdk
                            versionCode = 1
                            versionName = "1.0.0"
                        }
                    }
                    """.trimIndent() + "\n"
                )
            }
            ProjectType.HTML_WEB -> {
                File(projectDir, "index.html").writeText(
                    "<!doctype html>\n<html><head><meta charset=\"utf-8\"><title>$name</title></head><body><h1>$name</h1></body></html>\n"
                )
            }
            ProjectType.FLUTTER -> {
                File(projectDir, "pubspec.yaml").writeText("name: ${slug.replace('-', '_')}\ndescription: $name\nversion: 1.0.0+1\n")
                File(projectDir, "lib").mkdirs()
                File(projectDir, "lib/main.dart").writeText("// Entry point for $name\nvoid main() {}\n")
            }
            ProjectType.REACT_NATIVE -> {
                File(projectDir, "package.json").writeText("{\"name\":\"$slug\",\"version\":\"1.0.0\",\"dependencies\":{\"react-native\":\"*\"}}\n")
                File(projectDir, "android").mkdirs()
            }
            ProjectType.PYTHON_ANDROID -> {
                File(projectDir, "main.py").writeText("# $name\nprint(\"Hello from $name\")\n")
            }
            ProjectType.UNKNOWN -> {
                File(projectDir, "README.md").writeText("# $name\n\nCreated in APKJet.\n")
            }
        }

        // Write workflow file
        val workflowFile = File(projectDir, WorkflowAdapterGenerator.WORKFLOW_PATH)
        workflowFile.parentFile?.mkdirs()
        workflowFile.writeText(
            WorkflowAdapterGenerator.generateWorkflowYaml(
                projectType = projectType,
                compileSdk = compileSdk
            )
        )

        val detected = ProjectDetector.detect(projectDir)
        val project = ProjectEntity(
            id = id,
            name = name.trim(),
            slug = slug,
            localPath = projectDir.absolutePath,
            projectType = detected.type.name,
            detectedLanguage = detected.detectedLanguage,
            buildSystem = detected.buildSystem,
            packageName = detected.packageName.ifBlank { cleanPkg },
            versionName = detected.versionName,
            versionCode = detected.versionCode,
            compileSdk = detected.compileSdk,
            targetSdk = detected.targetSdk,
            minSdk = detected.minSdk,
            aiSourceTag = aiSource.name,
            hasWorkflowFile = detected.hasWorkflowFile,
            fileCount = detected.fileCount,
            totalBytes = detected.totalBytes
        )
        db.projectDao().upsert(project)
        val snap = snapshotManager.createSnapshot(id, projectDir, "Initial scaffold", aiSource.displayName)
        db.snapshotDao().insert(snap)
        project
    }

    suspend fun importZipAsNewProject(
        zipUri: Uri,
        projectNameOverride: String?,
        aiSource: AiSourceTag
    ): ProjectEntity = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val projectDir = File(projectsRoot, id)
        val input = context.contentResolver.openInputStream(zipUri)
            ?: throw IllegalStateException("Could not open selected ZIP file.")

        val extractResult = input.use { ZipSecurityExtractor.extractSafely(it, projectDir, stripCommonRoot = true) }
        val inferredName = projectNameOverride?.takeIf { it.isNotBlank() }
            ?: extractResult.strippedRootFolder?.takeIf { it.isNotBlank() }
            ?: "Imported App"

        val detected = ProjectDetector.detect(projectDir)
        val project = ProjectEntity(
            id = id,
            name = inferredName.trim(),
            slug = sanitizeSlug(inferredName),
            localPath = projectDir.absolutePath,
            projectType = detected.type.name,
            detectedLanguage = detected.detectedLanguage,
            buildSystem = detected.buildSystem,
            packageName = detected.packageName,
            versionName = detected.versionName,
            versionCode = detected.versionCode,
            compileSdk = detected.compileSdk,
            targetSdk = detected.targetSdk,
            minSdk = detected.minSdk,
            aiSourceTag = aiSource.name,
            hasWorkflowFile = detected.hasWorkflowFile,
            fileCount = detected.fileCount,
            totalBytes = detected.totalBytes
        )
        db.projectDao().upsert(project)
        val snap = snapshotManager.createSnapshot(id, projectDir, "Initial import (${aiSource.displayName})", aiSource.displayName)
        db.snapshotDao().insert(snap)
        project
    }

    suspend fun importZipFromFileAsNewProject(
        zipFile: File,
        name: String,
        owner: String,
        repo: String,
        branch: String,
        syncedSha: String
    ): ProjectEntity = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val projectDir = File(projectsRoot, id)
        FileInputStream(zipFile).use { fis ->
            ZipSecurityExtractor.extractSafely(fis, projectDir, stripCommonRoot = true)
        }
        val detected = ProjectDetector.detect(projectDir)
        val project = ProjectEntity(
            id = id,
            name = name.trim(),
            slug = sanitizeSlug(name),
            localPath = projectDir.absolutePath,
            projectType = detected.type.name,
            detectedLanguage = detected.detectedLanguage,
            buildSystem = detected.buildSystem,
            packageName = detected.packageName,
            versionName = detected.versionName,
            versionCode = detected.versionCode,
            compileSdk = detected.compileSdk,
            targetSdk = detected.targetSdk,
            minSdk = detected.minSdk,
            githubOwner = owner,
            githubRepo = repo,
            githubBranch = branch,
            aiSourceTag = AiSourceTag.GITHUB.name,
            hasWorkflowFile = detected.hasWorkflowFile,
            lastSyncedSha = syncedSha,
            fileCount = detected.fileCount,
            totalBytes = detected.totalBytes
        )
        db.projectDao().upsert(project)
        val snap = snapshotManager.createSnapshot(id, projectDir, "GitHub clone ($branch)", "GitHub")
        db.snapshotDao().insert(snap)
        project
    }

    /**
     * Stages an incoming ZIP against an existing project and generates a full SHA-256
     * diff review queue without touching existing project files.
     */
    suspend fun stageZipForDiff(
        projectId: String,
        zipUri: Uri,
        sourceTag: AiSourceTag
    ): Int = withContext(Dispatchers.IO) {
        val project = db.projectDao().getById(projectId) ?: error("Project not found")
        val existingDir = File(project.localPath)
        val stagingDir = File(stagingRoot, projectId)
        val input = context.contentResolver.openInputStream(zipUri)
            ?: throw IllegalStateException("Could not open selected ZIP file.")

        input.use { ZipSecurityExtractor.extractSafely(it, stagingDir, stripCommonRoot = true) }
        val latestSnap = db.snapshotDao().getLatestForProject(projectId)
        val sessionId = UUID.randomUUID().toString()
        val changes = FileDiffEngine.compareDirectories(
            projectId = projectId,
            sessionId = sessionId,
            sourceTag = sourceTag.displayName,
            existingDir = existingDir,
            incomingStagingDir = stagingDir,
            baselineManifestJson = latestSnap?.manifestJson,
            partialImportOnly = false
        )
        db.pendingChangeDao().clearForProject(projectId)
        db.pendingChangeDao().insertAll(changes)

        val actionable = changes.count { it.status != FileDiffStatus.UNCHANGED.name }
        db.projectDao().upsert(project.copy(pendingChangesCount = actionable))
        actionable
    }

    suspend fun stageDirectoryForDiff(
        projectId: String,
        incomingDir: File,
        sourceTagLabel: String,
        partialImportOnly: Boolean = false
    ): Int = withContext(Dispatchers.IO) {
        val project = db.projectDao().getById(projectId) ?: error("Project not found")
        val existingDir = File(project.localPath)
        val latestSnap = db.snapshotDao().getLatestForProject(projectId)
        val sessionId = UUID.randomUUID().toString()
        val changes = FileDiffEngine.compareDirectories(
            projectId = projectId,
            sessionId = sessionId,
            sourceTag = sourceTagLabel,
            existingDir = existingDir,
            incomingStagingDir = incomingDir,
            baselineManifestJson = latestSnap?.manifestJson,
            partialImportOnly = partialImportOnly
        )
        db.pendingChangeDao().clearForProject(projectId)
        db.pendingChangeDao().insertAll(changes)

        val actionable = changes.count { it.status != FileDiffStatus.UNCHANGED.name }
        db.projectDao().upsert(project.copy(pendingChangesCount = actionable))
        actionable
    }

    suspend fun stageSingleFileForDiff(
        projectId: String,
        fileUri: Uri,
        targetRelPath: String,
        sourceTag: AiSourceTag
    ): Int = withContext(Dispatchers.IO) {
        val cleanRel = targetRelPath.trim().trimStart('/').replace('\\', '/')
        if (cleanRel.isBlank() || cleanRel.contains("..") || cleanRel.contains("\u0000")) {
            throw SecurityException("Invalid target relative path.")
        }
        val stagingDir = File(stagingRoot, "${projectId}_single")
        stagingDir.deleteRecursively()
        val targetFile = File(stagingDir, cleanRel).canonicalFile
        if (!targetFile.path.startsWith(stagingDir.canonicalPath + File.separator)) {
            throw SecurityException("Path traversal blocked.")
        }
        targetFile.parentFile?.mkdirs()
        val input = context.contentResolver.openInputStream(fileUri)
            ?: throw IllegalStateException("Could not open selected source file.")
        input.use { inp ->
            FileOutputStream(targetFile).use { out -> inp.copyTo(out) }
        }
        stageDirectoryForDiff(projectId, stagingDir, sourceTag.displayName, partialImportOnly = true)
    }

    suspend fun updateChangeResolution(change: PendingChangeEntity, resolution: DiffResolution) {
        db.pendingChangeDao().update(change.copy(resolution = resolution.name))
    }

    suspend fun setAllChangeResolutions(projectId: String, resolution: DiffResolution) {
        db.pendingChangeDao().updateAllResolutions(projectId, resolution.name)
    }

    suspend fun saveMergedFileContent(change: PendingChangeEntity, mergedText: String) =
        withContext(Dispatchers.IO) {
            val stagedPath = change.stagedFilePath
                ?: File(stagingRoot, "${change.projectId}/${change.relativePath}").absolutePath
            val staged = File(stagedPath)
            staged.parentFile?.mkdirs()
            staged.writeText(mergedText)
            db.pendingChangeDao().update(
                change.copy(
                    stagedFilePath = staged.absolutePath,
                    resolution = DiffResolution.MERGED.name
                )
            )
        }

    /**
     * Automatically saves a recovery snapshot, then applies only ACCEPTED/MERGED changes.
     */
    suspend fun applySelectedChanges(projectId: String): Pair<Int, SnapshotEntity> =
        withContext(Dispatchers.IO) {
            val project = db.projectDao().getById(projectId) ?: error("Project not found")
            val projectDir = File(project.localPath)
            val changes = db.pendingChangeDao().getForProject(projectId)
            val toApply = changes.filter {
                it.status != FileDiffStatus.UNCHANGED.name &&
                    (it.resolution == DiffResolution.ACCEPTED.name || it.resolution == DiffResolution.MERGED.name)
            }
            if (toApply.isEmpty()) error("No changes marked Accept or Merged.")

            val backup = snapshotManager.createSnapshot(
                projectId = projectId,
                projectDir = projectDir,
                label = "Pre-apply backup (${toApply.size} files)",
                sourceTag = "Auto-Backup"
            )
            db.snapshotDao().insert(backup)

            val canonicalRoot = projectDir.canonicalFile
            val rootPrefix = canonicalRoot.path + File.separator

            for (ch in toApply) {
                val dest = File(canonicalRoot, ch.relativePath).canonicalFile
                if (!dest.path.startsWith(rootPrefix)) continue

                when (ch.status) {
                    FileDiffStatus.DELETED.name -> {
                        if (dest.exists()) dest.delete()
                    }
                    FileDiffStatus.RENAMED_CANDIDATE.name -> {
                        val oldPath = ch.oldRelativePath
                        if (!oldPath.isNullOrBlank()) {
                            val oldFile = File(canonicalRoot, oldPath).canonicalFile
                            if (oldFile.path.startsWith(rootPrefix) && oldFile.exists()) {
                                oldFile.delete()
                            }
                        }
                        val src = ch.stagedFilePath?.let { File(it) }
                        if (src != null && src.exists()) {
                            dest.parentFile?.mkdirs()
                            src.copyTo(dest, overwrite = true)
                        }
                    }
                    else -> {
                        val src = ch.stagedFilePath?.let { File(it) }
                        if (src != null && src.exists()) {
                            dest.parentFile?.mkdirs()
                            src.copyTo(dest, overwrite = true)
                        }
                    }
                }
            }

            // Clear staging & review queue
            db.pendingChangeDao().clearForProject(projectId)
            File(stagingRoot, projectId).deleteRecursively()
            File(stagingRoot, "${projectId}_single").deleteRecursively()

            // Re-detect project metadata
            refreshProjectMetadata(project.copy(pendingChangesCount = 0))
            toApply.size to backup
        }

    suspend fun clearPendingChanges(projectId: String) = withContext(Dispatchers.IO) {
        db.pendingChangeDao().clearForProject(projectId)
        File(stagingRoot, projectId).deleteRecursively()
        File(stagingRoot, "${projectId}_single").deleteRecursively()
        db.projectDao().getById(projectId)?.let {
            db.projectDao().upsert(it.copy(pendingChangesCount = 0))
        }
    }

    suspend fun saveSnapshot(projectId: String, label: String, sourceTag: String = "Manual"): SnapshotEntity =
        withContext(Dispatchers.IO) {
            val project = db.projectDao().getById(projectId) ?: error("Project not found")
            val snap = snapshotManager.createSnapshot(
                projectId = projectId,
                projectDir = File(project.localPath),
                label = label.ifBlank { "Snapshot" },
                sourceTag = sourceTag
            )
            db.snapshotDao().insert(snap)
            snap
        }

    suspend fun restoreSnapshot(projectId: String, snapshot: SnapshotEntity) =
        withContext(Dispatchers.IO) {
            val project = db.projectDao().getById(projectId) ?: error("Project not found")
            val projectDir = File(project.localPath)
            // Always take safety backup before restoring!
            val safety = snapshotManager.createSnapshot(projectId, projectDir, "Before restore", "Safety Backup")
            db.snapshotDao().insert(safety)
            snapshotManager.restoreSnapshot(snapshot, projectDir)
            db.pendingChangeDao().clearForProject(projectId)
            refreshProjectMetadata(project.copy(pendingChangesCount = 0))
        }

    suspend fun writeProjectFile(projectId: String, relativePath: String, content: String): ProjectEntity =
        withContext(Dispatchers.IO) {
            val project = db.projectDao().getById(projectId) ?: error("Project not found")
            val root = File(project.localPath).canonicalFile
            val target = File(root, relativePath).canonicalFile
            if (!target.path.startsWith(root.path + File.separator)) {
                throw SecurityException("Blocked write outside project directory.")
            }
            target.parentFile?.mkdirs()
            target.writeText(content)
            refreshProjectMetadata(project)
        }

    suspend fun exportProjectZip(projectId: String, outputStream: OutputStream): Long =
        withContext(Dispatchers.IO) {
            val project = db.projectDao().getById(projectId) ?: error("Project not found")
            val tmpZip = File(exportsRoot, "${project.slug}.zip")
            val (_, bytes) = ZipSecurityExtractor.zipDirectory(File(project.localPath), tmpZip)
            FileInputStream(tmpZip).use { it.copyTo(outputStream) }
            bytes
        }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        val project = db.projectDao().getById(projectId) ?: return@withContext
        File(project.localPath).deleteRecursively()
        File(stagingRoot, projectId).deleteRecursively()
        db.projectDao().delete(project)
    }

    suspend fun registerDownloadedApk(
        projectId: String?,
        buildRecordId: String?,
        projectName: String,
        file: File,
        buildType: String
    ): ApkDownloadEntity = withContext(Dispatchers.IO) {
        val meta = if (file.name.endsWith(".apk", true)) {
            ApkBridge.inspectApk(context, file)
        } else null
        val isInstalled = meta?.let { ApkBridge.isPackageInstalled(context, it.packageName, it.versionCode) } ?: false
        val entity = ApkDownloadEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            buildRecordId = buildRecordId,
            projectName = projectName,
            fileName = file.name.substringAfter("_"),
            packageName = meta?.packageName ?: "AAB Bundle",
            versionName = meta?.versionName ?: "1.0.0",
            versionCode = meta?.versionCode ?: 1,
            buildType = buildType,
            fileSizeBytes = file.length(),
            localFilePath = file.absolutePath,
            signingInfo = meta?.signingSha256 ?: "Play App Signing",
            installedState = if (isInstalled) InstallState.INSTALLED.name else InstallState.NOT_INSTALLED.name
        )
        db.apkDownloadDao().upsert(entity)
        entity
    }

    suspend fun refreshApkInstallStatuses() = withContext(Dispatchers.IO) {
        val all = db.apkDownloadDao().getAll()
        for (apk in all) {
            if (!apk.fileName.endsWith(".apk", true)) continue
            val installed = ApkBridge.isPackageInstalled(context, apk.packageName, apk.versionCode)
            val newState = when {
                installed -> InstallState.INSTALLED.name
                apk.installedState == InstallState.INSTALL_REQUESTED.name -> InstallState.NOT_INSTALLED.name
                else -> apk.installedState
            }
            if (newState != apk.installedState) {
                db.apkDownloadDao().upsert(apk.copy(installedState = newState))
            }
        }
    }

    suspend fun markApkInstallRequested(apk: ApkDownloadEntity, error: String = "") {
        db.apkDownloadDao().upsert(
            apk.copy(
                installedState = if (error.isBlank()) InstallState.INSTALL_REQUESTED.name else InstallState.FAILED.name,
                installError = error
            )
        )
    }

    suspend fun deleteApkDownload(apk: ApkDownloadEntity) = withContext(Dispatchers.IO) {
        runCatching { File(apk.localFilePath).delete() }
        db.apkDownloadDao().deleteById(apk.id)
    }

    suspend fun getLocalStorageUsageBytes(): Long = withContext(Dispatchers.IO) {
        listOf(projectsRoot, stagingRoot, apksRoot, exportsRoot, File(context.filesDir, "snapshots"))
            .sumOf { dir -> if (dir.exists()) dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L }
    }

    suspend fun clearStagingAndExports() = withContext(Dispatchers.IO) {
        stagingRoot.deleteRecursively(); stagingRoot.mkdirs()
        exportsRoot.deleteRecursively(); exportsRoot.mkdirs()
    }

    suspend fun refreshProjectMetadata(project: ProjectEntity): ProjectEntity {
        val detected = ProjectDetector.detect(File(project.localPath))
        val updated = project.copy(
            projectType = detected.type.name,
            detectedLanguage = detected.detectedLanguage,
            buildSystem = detected.buildSystem,
            packageName = detected.packageName.ifBlank { project.packageName },
            versionName = detected.versionName,
            versionCode = detected.versionCode,
            compileSdk = detected.compileSdk,
            targetSdk = detected.targetSdk,
            minSdk = detected.minSdk,
            hasWorkflowFile = detected.hasWorkflowFile,
            fileCount = detected.fileCount,
            totalBytes = detected.totalBytes,
            lastModifiedAt = System.currentTimeMillis()
        )
        db.projectDao().upsert(updated)
        return updated
    }

    fun listProjectFiles(projectDir: File): List<String> {
        if (!projectDir.exists()) return emptyList()
        return projectDir.walkTopDown()
            .filter { it.isFile && !it.absolutePath.contains("${File.separator}.git${File.separator}") }
            .map { it.relativeTo(projectDir).path.replace('\\', '/') }
            .sorted()
            .toList()
    }

    private fun sanitizeSlug(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "apkjet-app" }
}
