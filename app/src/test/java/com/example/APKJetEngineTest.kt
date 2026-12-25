package com.example

import com.example.data.FileDiffStatus
import com.example.data.ProjectType
import com.example.engine.FileDiffEngine
import com.example.engine.ProjectDetector
import com.example.engine.ZipSecurityExtractor
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class APKJetEngineTest {

    @Test
    fun zipExtractor_blocksPathTraversalEntries() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("../../evil.sh"))
            zos.write("rm -rf /".toByteArray())
            zos.closeEntry()
        }
        val dest = Files.createTempDirectory("apkjet_slip_test").toFile()
        try {
            ZipSecurityExtractor.extractSafely(ByteArrayInputStream(baos.toByteArray()), dest)
            fail("Expected SecurityException for path traversal entry")
        } catch (_: SecurityException) {
            // Expected safeguard
        } finally {
            dest.deleteRecursively()
        }
    }

    @Test
    fun zipExtractor_unwrapsSingleRootFolder() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("my-ai-repo-main/app/build.gradle.kts"))
            zos.write("android { compileSdk = 36 }".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("my-ai-repo-main/app/src/Main.kt"))
            zos.write("fun main() {}".toByteArray())
            zos.closeEntry()
        }
        val dest = Files.createTempDirectory("apkjet_unwrap_test").toFile()
        try {
            val res = ZipSecurityExtractor.extractSafely(ByteArrayInputStream(baos.toByteArray()), dest)
            assertEquals("my-ai-repo-main", res.strippedRootFolder)
            assertTrue(File(dest, "app/build.gradle.kts").exists())
            val info = ProjectDetector.detect(dest)
            assertEquals(ProjectType.ANDROID_KOTLIN, info.type)
            assertEquals(36, info.compileSdk)
        } finally {
            dest.deleteRecursively()
        }
    }

    @Test
    fun diffEngine_detectsNewModifiedDeletedConflictAndRename() {
        val baseDir = Files.createTempDirectory("apkjet_base").toFile()
        val localDir = Files.createTempDirectory("apkjet_local").toFile()
        val incomingDir = Files.createTempDirectory("apkjet_incoming").toFile()
        try {
            // Baseline
            File(baseDir, "unchanged.txt").writeText("same")
            File(baseDir, "modified.txt").writeText("v1")
            File(baseDir, "conflict.txt").writeText("base")
            File(baseDir, "oldname.txt").writeText("unique-rename-body-123")
            File(baseDir, "removed.txt").writeText("bye")

            val baselineJson = FileDiffEngine.serializeManifest(FileDiffEngine.buildManifest(baseDir))

            // Local
            File(localDir, "unchanged.txt").writeText("same")
            File(localDir, "modified.txt").writeText("v1")
            File(localDir, "conflict.txt").writeText("local-edit")
            File(localDir, "oldname.txt").writeText("unique-rename-body-123")
            File(localDir, "removed.txt").writeText("bye")

            // Incoming
            File(incomingDir, "unchanged.txt").writeText("same")
            File(incomingDir, "modified.txt").writeText("v2")
            File(incomingDir, "conflict.txt").writeText("incoming-edit")
            File(incomingDir, "newname.txt").writeText("unique-rename-body-123")
            File(incomingDir, "brandnew.txt").writeText("hello")

            val changes = FileDiffEngine.compareDirectories(
                projectId = "p1",
                sessionId = "s1",
                sourceTag = "Claude AI",
                existingDir = localDir,
                incomingStagingDir = incomingDir,
                baselineManifestJson = baselineJson
            ).associateBy { it.relativePath }

            assertEquals(FileDiffStatus.UNCHANGED.name, changes["unchanged.txt"]?.status)
            assertEquals(FileDiffStatus.MODIFIED.name, changes["modified.txt"]?.status)
            assertEquals(FileDiffStatus.CONFLICT.name, changes["conflict.txt"]?.status)
            assertEquals(FileDiffStatus.NEW.name, changes["brandnew.txt"]?.status)
            assertEquals(FileDiffStatus.DELETED.name, changes["removed.txt"]?.status)
            assertEquals(FileDiffStatus.RENAMED_CANDIDATE.name, changes["newname.txt"]?.status)
            assertEquals("oldname.txt", changes["newname.txt"]?.oldRelativePath)
        } finally {
            baseDir.deleteRecursively()
            localDir.deleteRecursively()
            incomingDir.deleteRecursively()
        }
    }
}
