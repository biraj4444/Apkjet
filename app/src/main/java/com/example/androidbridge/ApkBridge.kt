package com.example.androidbridge

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest

data class ApkMetadata(
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val signingSha256: String
)

/**
 * Native Android bridge for APK inspection, secure FileProvider installation,
 * installed package verification, app launching, Termux launch, and external AI URLs.
 */
object ApkBridge {
    const val TERMUX_PACKAGE = "com.termux"
    const val CLAUDE_AI_URL = "https://claude.ai"
    const val AI_STUDIO_URL = "https://aistudio.google.com"
    const val GITHUB_TOKEN_SETTINGS_URL = "https://github.com/settings/tokens/new?scopes=repo,workflow,read:user&description=APKJet+Android"

    fun inspectApk(context: Context, apkFile: File): ApkMetadata {
        return runCatching {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
            val info: PackageInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            }
            if (info == null) {
                return ApkMetadata("Unknown", "1.0.0", 1, "Unavailable")
            }
            val pkg = info.packageName.orEmpty().ifBlank { "Unknown" }
            val vName = info.versionName.orEmpty().ifBlank { "1.0.0" }
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
            val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()?.toByteArray()
            }
            val sha = sigBytes?.let { bytes ->
                MessageDigest.getInstance("SHA-256").digest(bytes)
                    .joinToString(":") { "%02X".format(it) }
                    .take(23) + "…"
            } ?: "Unsigned / Unknown"
            ApkMetadata(pkg, vName, vCode, sha)
        }.getOrDefault(ApkMetadata("Unknown", "1.0.0", 1, "Unavailable"))
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun installApk(context: Context, apkFile: File): Result<Unit> = runCatching {
        if (!apkFile.exists()) error("APK file not found on device storage.")
        if (!apkFile.name.endsWith(".apk", ignoreCase = true)) {
            error("Only .apk files can be installed directly. AAB bundles are uploaded to Google Play.")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String): Result<Unit> = runCatching {
        if (!file.exists()) error("File not found.")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun isPackageInstalled(context: Context, packageName: String, expectedVersionCode: Int? = null): Boolean {
        if (packageName.isBlank() || packageName == "Unknown") return false
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            if (expectedVersionCode == null) true
            else {
                val installedCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode.toInt()
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode
                }
                installedCode >= expectedVersionCode
            }
        }.getOrDefault(false)
    }

    fun launchInstalledApp(context: Context, packageName: String): Boolean {
        if (packageName.isBlank() || packageName == "Unknown") return false
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun isTermuxInstalled(context: Context): Boolean = isPackageInstalled(context, TERMUX_PACKAGE)

    fun launchTermux(context: Context): Boolean = launchInstalledApp(context, TERMUX_PACKAGE)

    fun openUrl(context: Context, url: String): Boolean {
        val safeUri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = safeUri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") return false
        val intent = Intent(Intent.ACTION_VIEW, safeUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${"%.1f".format(bytes / 1024.0)} KB"
            bytes < 1024 * 1024 * 1024 -> "${"%.2f".format(bytes / (1024.0 * 1024.0))} MB"
            else -> "${"%.2f".format(bytes / (1024.0 * 1024.0 * 1024.0))} GB"
        }
    }
}
