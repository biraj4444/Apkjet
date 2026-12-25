package com.example.engine

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ZipExtractResult(
    val fileCount: Int,
    val totalBytes: Long,
    val strippedRootFolder: String?
)

/**
 * Safely extracts and creates ZIP archives with strict Zip Slip path traversal
 * protection, file-count limits, and decompression bomb size caps.
 */
object ZipSecurityExtractor {
    const val MAX_ENTRIES = 10_000
    const val MAX_SINGLE_FILE_BYTES = 25L * 1024L * 1024L // 25 MB
    const val MAX_TOTAL_BYTES = 150L * 1024L * 1024L // 150 MB
    private const val BUFFER_SIZE = 8192

    private val IGNORED_PREFIXES = listOf("__MACOSX/", ".git/")

    fun extractSafely(
        inputStream: InputStream,
        destinationDir: File,
        stripCommonRoot: Boolean = true
    ): ZipExtractResult {
        if (destinationDir.exists()) {
            destinationDir.deleteRecursively()
        }
        destinationDir.mkdirs()

        // First pass: extract to destinationDir securely, tracking top-level directories
        val canonicalDest = destinationDir.canonicalFile
        val canonicalDestPrefix = canonicalDest.path + File.separator
        val topLevelEntries = mutableSetOf<String>()
        var entryCount = 0
        var totalBytes = 0L
        val buffer = ByteArray(BUFFER_SIZE)

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val rawName = entry.name.replace('\\', '/')
                if (rawName.isNotBlank() && IGNORED_PREFIXES.none { rawName.startsWith(it) }) {
                    validateEntryName(rawName)
                    entryCount++
                    if (entryCount > MAX_ENTRIES) {
                        destinationDir.deleteRecursively()
                        throw SecurityException("ZIP exceeds maximum entry limit ($MAX_ENTRIES files).")
                    }

                    val firstSeg = rawName.trimStart('/').substringBefore('/')
                    if (firstSeg.isNotEmpty()) topLevelEntries.add(firstSeg)

                    val targetFile = File(canonicalDest, rawName).canonicalFile
                    if (!targetFile.path.startsWith(canonicalDestPrefix)) {
                        destinationDir.deleteRecursively()
                        throw SecurityException("Blocked unsafe path traversal entry: $rawName")
                    }

                    if (entry.isDirectory) {
                        targetFile.mkdirs()
                    } else {
                        targetFile.parentFile?.mkdirs()
                        var entryBytes = 0L
                        FileOutputStream(targetFile).use { fos ->
                            var read = zis.read(buffer)
                            while (read != -1) {
                                entryBytes += read
                                totalBytes += read
                                if (entryBytes > MAX_SINGLE_FILE_BYTES) {
                                    destinationDir.deleteRecursively()
                                    throw SecurityException("File '$rawName' exceeds 25 MB safety limit.")
                                }
                                if (totalBytes > MAX_TOTAL_BYTES) {
                                    destinationDir.deleteRecursively()
                                    throw SecurityException("ZIP exceeds 150 MB extracted safety limit.")
                                }
                                fos.write(buffer, 0, read)
                                read = zis.read(buffer)
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        // Strip single wrapper directory (common in GitHub / Google AI Studio ZIPs)
        var strippedRoot: String? = null
        if (stripCommonRoot && topLevelEntries.size == 1) {
            val soleName = topLevelEntries.first()
            val soleDir = File(canonicalDest, soleName)
            if (soleDir.isDirectory) {
                strippedRoot = soleName
                val tempSibling = File(canonicalDest.parentFile, "${canonicalDest.name}_unwrap_${System.nanoTime()}")
                soleDir.renameTo(tempSibling)
                canonicalDest.deleteRecursively()
                tempSibling.renameTo(canonicalDest)
            }
        }

        return ZipExtractResult(
            fileCount = canonicalDest.walkTopDown().count { it.isFile },
            totalBytes = canonicalDest.walkTopDown().filter { it.isFile }.sumOf { it.length() },
            strippedRootFolder = strippedRoot
        )
    }

    private fun validateEntryName(rawName: String) {
        if (rawName.startsWith("/") || rawName.contains("\u0000")) {
            throw SecurityException("Blocked absolute or null-byte ZIP path: $rawName")
        }
        val segments = rawName.split('/')
        if (segments.any { it == ".." }) {
            throw SecurityException("Blocked parent directory traversal in ZIP: $rawName")
        }
        if (rawName.length >= 2 && rawName[1] == ':' && rawName[0].isLetter()) {
            throw SecurityException("Blocked drive-letter ZIP path: $rawName")
        }
    }

    fun zipDirectory(sourceDir: File, outputZip: File): Pair<Int, Long> {
        outputZip.parentFile?.mkdirs()
        var fileCount = 0
        var totalBytes = 0L
        val rootPath = sourceDir.canonicalFile.toPath()

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputZip))).use { zos ->
            val files = sourceDir.walkTopDown()
                .filter { it.isFile && !it.absolutePath.contains("${File.separator}.git${File.separator}") }
                .toList()
            for (file in files) {
                val relPath = rootPath.relativize(file.canonicalFile.toPath()).toString().replace('\\', '/')
                val entry = ZipEntry(relPath)
                zos.putNextEntry(entry)
                FileInputStream(file).use { fis ->
                    val copied = fis.copyTo(zos, BUFFER_SIZE)
                    totalBytes += copied
                }
                zos.closeEntry()
                fileCount++
            }
        }
        return fileCount to totalBytes
    }
}
