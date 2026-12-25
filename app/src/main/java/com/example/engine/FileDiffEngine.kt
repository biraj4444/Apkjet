package com.example.engine

import com.example.data.DiffLine
import com.example.data.DiffResolution
import com.example.data.FileDiffStatus
import com.example.data.PendingChangeEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class FileHashEntry(
    val path: String,
    val hash: String,
    val size: Long
)

/**
 * Compares existing project files against newly imported ZIP or single-file sources.
 * Uses SHA-256 content hashes, baseline snapshot manifests for 3-way CONFLICT detection,
 * content-match rename candidate discovery (requiring explicit user confirmation),
 * and bounded line-level unified diffs.
 */
object FileDiffEngine {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val listType = Types.newParameterizedType(List::class.java, FileHashEntry::class.java)
    private val manifestAdapter = moshi.adapter<List<FileHashEntry>>(listType)

    private val BINARY_EXTENSIONS = setOf(
        "png", "jpg", "jpeg", "webp", "gif", "ico", "bmp", "ttf", "otf", "woff", "woff2",
        "apk", "aab", "jar", "zip", "so", "dex", "class", "jks", "keystore", "pdf", "mp3", "mp4"
    )

    fun buildManifest(dir: File): List<FileHashEntry> {
        if (!dir.exists()) return emptyList()
        return dir.walkTopDown()
            .filter { it.isFile && !it.absolutePath.contains("${File.separator}.git${File.separator}") }
            .map { file ->
                val rel = file.relativeTo(dir).path.replace('\\', '/')
                FileHashEntry(path = rel, hash = sha256(file), size = file.length())
            }
            .sortedBy { it.path }
            .toList()
    }

    fun serializeManifest(entries: List<FileHashEntry>): String = manifestAdapter.toJson(entries)

    fun parseManifest(json: String?): Map<String, FileHashEntry> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            manifestAdapter.fromJson(json).orEmpty().associateBy { it.path }
        }.getOrDefault(emptyMap())
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            var n = input.read(buf)
            while (n != -1) {
                digest.update(buf, 0, n)
                n = input.read(buf)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun isBinary(path: String, file: File? = null): Boolean {
        val ext = path.substringAfterLast('.', "").lowercase()
        if (ext in BINARY_EXTENSIONS) return true
        if (file != null && file.exists() && file.length() > 0) {
            return runCatching {
                file.inputStream().use { input ->
                    val probe = ByteArray(minOf(512, file.length().toInt()))
                    val read = input.read(probe)
                    for (i in 0 until read) {
                        if (probe[i].toInt() == 0) return@runCatching true
                    }
                    false
                }
            }.getOrDefault(false)
        }
        return false
    }

    fun compareDirectories(
        projectId: String,
        sessionId: String,
        sourceTag: String,
        existingDir: File,
        incomingStagingDir: File,
        baselineManifestJson: String?,
        partialImportOnly: Boolean = false
    ): List<PendingChangeEntity> {
        val existingMap = buildManifest(existingDir).associateBy { it.path }
        val incomingMap = buildManifest(incomingStagingDir).associateBy { it.path }
        val baselineMap = parseManifest(baselineManifestJson)

        val allPaths = (existingMap.keys + incomingMap.keys).sorted()
        val rawResults = mutableListOf<PendingChangeEntity>()
        val deletedByHash = mutableMapOf<String, MutableList<String>>()
        val addedByHash = mutableMapOf<String, MutableList<String>>()

        for (path in allPaths) {
            val oldEntry = existingMap[path]
            val newEntry = incomingMap[path]
            val baseEntry = baselineMap[path]

            when {
                oldEntry == null && newEntry != null -> {
                    val staged = File(incomingStagingDir, path)
                    val lines = if (!isBinary(path, staged)) countLines(staged) else 0
                    val preview = if (!isBinary(path, staged)) buildAddedPreview(staged) else "[Binary file: ${newEntry.size} bytes]"
                    addedByHash.getOrPut(newEntry.hash) { mutableListOf() }.add(path)
                    rawResults.add(
                        PendingChangeEntity(
                            id = UUID.randomUUID().toString(),
                            projectId = projectId,
                            sessionId = sessionId,
                            sourceTag = sourceTag,
                            relativePath = path,
                            status = FileDiffStatus.NEW.name,
                            resolution = DiffResolution.PENDING.name,
                            newSizeBytes = newEntry.size,
                            newHash = newEntry.hash,
                            addedLines = lines,
                            stagedFilePath = staged.absolutePath,
                            unifiedDiffPreview = preview
                        )
                    )
                }

                oldEntry != null && newEntry == null -> {
                    if (partialImportOnly) continue
                    val oldFile = File(existingDir, path)
                    val lines = if (!isBinary(path, oldFile)) countLines(oldFile) else 0
                    val isConflict = baseEntry != null && baseEntry.hash != oldEntry.hash
                    deletedByHash.getOrPut(oldEntry.hash) { mutableListOf() }.add(path)
                    rawResults.add(
                        PendingChangeEntity(
                            id = UUID.randomUUID().toString(),
                            projectId = projectId,
                            sessionId = sessionId,
                            sourceTag = sourceTag,
                            relativePath = path,
                            status = if (isConflict) FileDiffStatus.CONFLICT.name else FileDiffStatus.DELETED.name,
                            resolution = DiffResolution.PENDING.name,
                            oldSizeBytes = oldEntry.size,
                            oldHash = oldEntry.hash,
                            removedLines = lines,
                            unifiedDiffPreview = if (isConflict) {
                                "[CONFLICT] Modified locally since snapshot, deleted in imported ZIP."
                            } else {
                                if (!isBinary(path, oldFile)) buildRemovedPreview(oldFile) else "[Binary file removed]"
                            }
                        )
                    )
                }

                oldEntry != null && newEntry != null -> {
                    if (oldEntry.hash == newEntry.hash) {
                        rawResults.add(
                            PendingChangeEntity(
                                id = UUID.randomUUID().toString(),
                                projectId = projectId,
                                sessionId = sessionId,
                                sourceTag = sourceTag,
                                relativePath = path,
                                status = FileDiffStatus.UNCHANGED.name,
                                resolution = DiffResolution.REJECTED.name,
                                oldSizeBytes = oldEntry.size,
                                newSizeBytes = newEntry.size,
                                oldHash = oldEntry.hash,
                                newHash = newEntry.hash
                            )
                        )
                    } else {
                        val oldFile = File(existingDir, path)
                        val newFile = File(incomingStagingDir, path)
                        val bothChanged = baseEntry != null &&
                            baseEntry.hash != oldEntry.hash &&
                            baseEntry.hash != newEntry.hash

                        val diff = if (!isBinary(path, oldFile) && !isBinary(path, newFile)) {
                            computeLineDiff(readLinesSafe(oldFile), readLinesSafe(newFile))
                        } else emptyList()

                        val added = diff.count { it.type == DiffLine.Type.ADD }
                        val removed = diff.count { it.type == DiffLine.Type.REMOVE }
                        val preview = if (diff.isEmpty()) {
                            "[Binary file changed: ${oldEntry.size} B -> ${newEntry.size} B]"
                        } else formatUnifiedPreview(diff)

                        rawResults.add(
                            PendingChangeEntity(
                                id = UUID.randomUUID().toString(),
                                projectId = projectId,
                                sessionId = sessionId,
                                sourceTag = sourceTag,
                                relativePath = path,
                                status = if (bothChanged) FileDiffStatus.CONFLICT.name else FileDiffStatus.MODIFIED.name,
                                resolution = DiffResolution.PENDING.name,
                                oldSizeBytes = oldEntry.size,
                                newSizeBytes = newEntry.size,
                                oldHash = oldEntry.hash,
                                newHash = newEntry.hash,
                                addedLines = added,
                                removedLines = removed,
                                stagedFilePath = newFile.absolutePath,
                                unifiedDiffPreview = preview
                            )
                        )
                    }
                }
            }
        }

        // Flag exact-hash deleted+added pairs as rename candidates (never assumed without user confirmation)
        val renamePairs = mutableMapOf<String, String>() // newPath -> oldPath
        for ((hash, deletedPaths) in deletedByHash) {
            val matchingAdded = addedByHash[hash].orEmpty()
            if (deletedPaths.size == 1 && matchingAdded.size == 1) {
                renamePairs[matchingAdded.first()] = deletedPaths.first()
            }
        }

        return rawResults.map { item ->
            val oldRenamed = renamePairs[item.relativePath]
            if (oldRenamed != null && item.status == FileDiffStatus.NEW.name) {
                item.copy(
                    status = FileDiffStatus.RENAMED_CANDIDATE.name,
                    oldRelativePath = oldRenamed,
                    unifiedDiffPreview = "Identical SHA-256 content match with deleted file:\n- $oldRenamed\n+ ${item.relativePath}\nConfirm rename before applying."
                )
            } else item
        }
    }

    fun computeLineDiff(oldLines: List<String>, newLines: List<String>): List<DiffLine> {
        // Bound LCS matrix for very large files to keep phone memory & UI responsive
        if (oldLines.size > 400 || newLines.size > 400) {
            val out = mutableListOf<DiffLine>()
            val max = maxOf(oldLines.size, newLines.size)
            for (i in 0 until max) {
                val o = oldLines.getOrNull(i)
                val n = newLines.getOrNull(i)
                when {
                    o == n && o != null -> out.add(DiffLine(DiffLine.Type.CONTEXT, i + 1, i + 1, o))
                    else -> {
                        if (o != null) out.add(DiffLine(DiffLine.Type.REMOVE, i + 1, null, o))
                        if (n != null) out.add(DiffLine(DiffLine.Type.ADD, null, i + 1, n))
                    }
                }
            }
            return out
        }

        val m = oldLines.size
        val n = newLines.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (oldLines[i] == newLines[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            if (oldLines[i] == newLines[j]) {
                result.add(DiffLine(DiffLine.Type.CONTEXT, i + 1, j + 1, oldLines[i]))
                i++
                j++
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                result.add(DiffLine(DiffLine.Type.REMOVE, i + 1, null, oldLines[i]))
                i++
            } else {
                result.add(DiffLine(DiffLine.Type.ADD, null, j + 1, newLines[j]))
                j++
            }
        }
        while (i < m) {
            result.add(DiffLine(DiffLine.Type.REMOVE, i + 1, null, oldLines[i]))
            i++
        }
        while (j < n) {
            result.add(DiffLine(DiffLine.Type.ADD, null, j + 1, newLines[j]))
            j++
        }
        return result
    }

    private fun formatUnifiedPreview(diff: List<DiffLine>): String {
        val interesting = mutableListOf<String>()
        diff.forEachIndexed { idx, line ->
            val nearChange = (maxOf(0, idx - 2)..minOf(diff.lastIndex, idx + 2)).any {
                diff[it].type != DiffLine.Type.CONTEXT
            }
            if (nearChange) {
                val prefix = when (line.type) {
                    DiffLine.Type.ADD -> "+"
                    DiffLine.Type.REMOVE -> "-"
                    DiffLine.Type.CONTEXT -> " "
                }
                interesting.add("$prefix ${line.content}")
            }
        }
        return interesting.take(250).joinToString("\n")
    }

    private fun buildAddedPreview(file: File): String =
        readLinesSafe(file).take(120).joinToString("\n") { "+ $it" }

    private fun buildRemovedPreview(file: File): String =
        readLinesSafe(file).take(120).joinToString("\n") { "- $it" }

    private fun countLines(file: File): Int = runCatching {
        if (file.length() > 2_000_000) 0 else file.bufferedReader().useLines { it.count() }
    }.getOrDefault(0)

    fun readLinesSafe(file: File): List<String> = runCatching {
        if (!file.exists() || file.length() > 1_500_000) emptyList() else file.readLines()
    }.getOrDefault(emptyList())

    fun readTextSafe(file: File): String = runCatching {
        if (!file.exists()) "" else if (file.length() > 1_000_000) file.readText().take(1_000_000) else file.readText()
    }.getOrDefault("")
}
