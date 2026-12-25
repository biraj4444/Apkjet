package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.androidbridge.ApkBridge
import com.example.data.ApkDownloadEntity
import com.example.data.InstallState
import com.example.ui.components.*
import com.example.ui.theme.*
import java.io.File

@Composable
fun DownloadsScreen(
    downloads: List<ApkDownloadEntity>,
    onInstallAttempt: (ApkDownloadEntity, String) -> Unit,
    onDeleteApk: (ApkDownloadEntity) -> Unit,
    onOpenTesting: (String) -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    var detailApk by remember { mutableStateOf<ApkDownloadEntity?>(null) }
    var permissionNeededFor by remember { mutableStateOf<ApkDownloadEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text("Downloads", style = MaterialTheme.typography.headlineMedium)
            Text(
                "${downloads.size} APK / AAB artifact(s) on device",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (downloads.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.Download,
                        title = "No APK artifacts yet",
                        description = "Run a remote SDK 36 build in the Builder tab, then download the resulting APK or AAB directly here to install, share, and test on this phone."
                    )
                }
            } else {
                items(downloads, key = { it.id }) { apk ->
                    val isApk = apk.fileName.endsWith(".apk", ignoreCase = true)
                    val isInstalled = apk.installedState == InstallState.INSTALLED.name
                    APKJetSurfaceCard(modifier = Modifier.testTag("download_card_${apk.id}")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = apk.fileName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${apk.projectName} · v${apk.versionName} (${apk.versionCode})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${ApkBridge.formatBytes(apk.fileSizeBytes)} · ${apk.buildType} · ${formatRelativeDate(apk.downloadedAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                            StatusPill(
                                label = when (apk.installedState) {
                                    InstallState.INSTALLED.name -> "INSTALLED"
                                    InstallState.INSTALL_REQUESTED.name -> "INSTALLING"
                                    InstallState.FAILED.name -> "FAILED"
                                    else -> if (isApk) "APK" else "AAB"
                                },
                                textColor = when (apk.installedState) {
                                    InstallState.INSTALLED.name -> StatusNew
                                    InstallState.FAILED.name -> StatusDeleted
                                    InstallState.INSTALL_REQUESTED.name -> StatusRunning
                                    else -> TextSecondary
                                },
                                bgColor = when (apk.installedState) {
                                    InstallState.INSTALLED.name -> StatusNewBg
                                    InstallState.FAILED.name -> StatusDeletedBg
                                    InstallState.INSTALL_REQUESTED.name -> StatusRunningBg
                                    else -> StatusUnchangedBg
                                }
                            )
                        }

                        if (apk.installError.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(apk.installError, style = MaterialTheme.typography.bodySmall, color = StatusDeleted)
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isApk) {
                                Button(
                                    onClick = {
                                        if (!ApkBridge.canRequestPackageInstalls(context)) {
                                            permissionNeededFor = apk
                                        } else {
                                            ApkBridge.installApk(context, File(apk.localFilePath))
                                                .onSuccess {
                                                    onInstallAttempt(apk, "")
                                                    onShowToast("Opened Android package installer")
                                                }
                                                .onFailure {
                                                    onInstallAttempt(apk, it.message ?: "Install intent failed")
                                                    onShowToast(it.message ?: "Install failed")
                                                }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("install_apk_${apk.id}")
                                ) {
                                    Icon(Icons.Outlined.InstallMobile, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isInstalled) "Reinstall" else "Install")
                                }
                            }
                            if (isInstalled && apk.packageName != "Unknown") {
                                OutlinedButton(
                                    onClick = {
                                        val launched = ApkBridge.launchInstalledApp(context, apk.packageName)
                                        if (!launched) onShowToast("Could not launch ${apk.packageName}")
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Open")
                                }
                            }
                            IconButton(
                                onClick = {
                                    ApkBridge.shareFile(
                                        context,
                                        File(apk.localFilePath),
                                        if (isApk) "application/vnd.android.package-archive" else "application/octet-stream",
                                        "Share ${apk.fileName}"
                                    ).onFailure { onShowToast(it.message ?: "Share failed") }
                                }
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = "Share APK")
                            }
                            IconButton(onClick = { detailApk = apk }) {
                                Icon(Icons.Outlined.Info, contentDescription = "Build details")
                            }
                            IconButton(onClick = { onDeleteApk(apk) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete APK", tint = StatusDeleted)
                            }
                        }
                    }
                }
            }
        }
    }

    permissionNeededFor?.let { apk ->
        AlertDialog(
            onDismissRequest = { permissionNeededFor = null },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Allow Unknown App Installs") },
            text = {
                Text(
                    "Android requires permission for APKJet to launch the system package installer for '${apk.fileName}'. Enable it in Settings, then return and tap Install.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        ApkBridge.openInstallPermissionSettings(context)
                        permissionNeededFor = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Open Settings") }
            },
            dismissButton = {
                TextButton(onClick = { permissionNeededFor = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }

    detailApk?.let { apk ->
        AlertDialog(
            onDismissRequest = { detailApk = null },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text(apk.fileName, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailRow("Project", apk.projectName)
                    DetailRow("Package", apk.packageName)
                    DetailRow("Version", "${apk.versionName} (${apk.versionCode})")
                    DetailRow("Size", ApkBridge.formatBytes(apk.fileSizeBytes))
                    DetailRow("Build type", apk.buildType)
                    DetailRow("Signing SHA-256", apk.signingInfo)
                    DetailRow("Status", apk.installedState)
                }
            },
            confirmButton = {
                if (apk.projectId != null) {
                    TextButton(
                        onClick = {
                            onOpenTesting(apk.projectId)
                            detailApk = null
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Log Test Result") }
                }
            },
            dismissButton = {
                TextButton(onClick = { detailApk = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
