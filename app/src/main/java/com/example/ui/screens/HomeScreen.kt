package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.androidbridge.ApkBridge
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun HomeScreen(
    projects: List<ProjectEntity>,
    builds: List<BuildRecordEntity>,
    downloads: List<ApkDownloadEntity>,
    githubConnected: Boolean,
    githubUsername: String,
    onNewProject: () -> Unit,
    onImportZip: () -> Unit,
    onOpenAiCoding: () -> Unit,
    onOpenGitHub: () -> Unit,
    onOpenBuilder: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenTermux: () -> Unit
) {
    val activeBuild = builds.firstOrNull {
        it.status == BuildStatus.QUEUED.name || it.status == BuildStatus.IN_PROGRESS.name
    }
    val lastBuild = builds.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header + GitHub connection pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.apkjet_logo),
                        contentDescription = "APKJet logo",
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Column {
                        Text(
                            text = "APKJet",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Build. Install. Test.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("home_github_status_chip")
                        .clickable(onClick = onOpenGitHub),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (githubConnected) StatusNew.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (githubConnected) StatusNew else StatusUnchanged)
                        )
                        Text(
                            text = if (githubConnected && githubUsername.isNotBlank()) "@$githubUsername"
                            else if (githubConnected) "GitHub" else "Connect GH",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Active build runner card (genuine only)
        if (activeBuild != null) {
            item {
                APKJetSurfaceCard(
                    onClick = onOpenBuilder,
                    backgroundColor = StatusRunningBg,
                    borderColor = StatusRunning.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Active Remote Build",
                                style = MaterialTheme.typography.labelMedium,
                                color = StatusRunning
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${activeBuild.projectName} · ${activeBuild.branch}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "SDK ${activeBuild.sdkVersion} · ${activeBuild.gradleTask}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = StatusRunning,
                            strokeWidth = 2.dp
                        )
                    }
                }
            }
        }

        // Last build status + summary stats
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                APKJetSurfaceCard(
                    modifier = Modifier.weight(1.4f),
                    onClick = onOpenBuilder
                ) {
                    Text(
                        text = "LAST BUILD",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    if (lastBuild != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BuildStatusBadge(lastBuild.status)
                            Text(
                                text = "SDK ${lastBuild.sdkVersion}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = lastBuild.projectName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "No builds yet",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "GitHub Actions · SDK 36",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                APKJetSurfaceCard(
                    modifier = Modifier.weight(0.8f),
                    onClick = onOpenDownloads
                ) {
                    Text(
                        text = "PROJECTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = projects.size.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${downloads.size} APK(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Quick Actions 2x3 Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "Quick actions")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Outlined.Add,
                        label = "New Project",
                        testTag = "qa_new_project",
                        modifier = Modifier.weight(1f),
                        onClick = onNewProject
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.FolderZip,
                        label = "Import ZIP",
                        testTag = "qa_import_zip",
                        modifier = Modifier.weight(1f),
                        onClick = onImportZip
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.AutoAwesome,
                        label = "AI Coding",
                        testTag = "qa_ai_coding",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenAiCoding
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Outlined.CloudSync,
                        label = "GitHub",
                        testTag = "qa_github",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenGitHub
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.RocketLaunch,
                        label = "Build APK",
                        testTag = "qa_build_apk",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenBuilder
                    )
                    QuickActionTile(
                        icon = Icons.Outlined.Download,
                        label = "Downloads",
                        testTag = "qa_downloads",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDownloads
                    )
                }
            }
        }

        // Termux Companion strip
        item {
            APKJetSurfaceCard(
                onClick = onOpenTermux,
                backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Terminal,
                            contentDescription = "Termux tools",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Termux & Cloudflare CLI", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Copy Git, Node, Python & Wrangler commands",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Recent Projects
        item {
            SectionHeader(title = "Recent projects")
        }

        if (projects.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.FolderZip,
                    title = "Import your first project",
                    description = "Generate code in Claude AI or Google AI Studio, then import the ZIP or connect a GitHub repo to compare diffs and build SDK 36 APKs.",
                    actionLabel = "Import ZIP",
                    actionTag = "home_empty_import_zip",
                    onAction = onImportZip
                )
            }
        } else {
            items(projects.take(4), key = { it.id }) { project ->
                APKJetSurfaceCard(
                    onClick = { onOpenProject(project.id) },
                    modifier = Modifier.testTag("recent_project_${project.slug}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = projectTypeIcon(project.projectType),
                                contentDescription = project.projectType,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = project.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${project.detectedLanguage} · ${if (project.githubRepo.isNotBlank()) "${project.githubOwner}/${project.githubRepo}" else "Local workspace"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (project.pendingChangesCount > 0) {
                            StatusPill(
                                label = "${project.pendingChangesCount} DIFF",
                                textColor = StatusModified,
                                bgColor = StatusModifiedBg
                            )
                        } else {
                            BuildStatusBadge(project.lastBuildStatus)
                        }
                    }
                }
            }
        }

        // Recently downloaded APKs
        if (downloads.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recent APKs",
                    actionLabel = "View all",
                    onAction = onOpenDownloads
                )
            }
            items(downloads.take(2), key = { it.id }) { apk ->
                APKJetSurfaceCard(onClick = onOpenDownloads) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = apk.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "v${apk.versionName} (${apk.versionCode}) · ${ApkBridge.formatBytes(apk.fileSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            label = if (apk.installedState == InstallState.INSTALLED.name) "INSTALLED" else apk.buildType.uppercase(),
                            textColor = if (apk.installedState == InstallState.INSTALLED.name) StatusNew else TextSecondary,
                            bgColor = if (apk.installedState == InstallState.INSTALLED.name) StatusNewBg else StatusUnchangedBg
                        )
                    }
                }
            }
        }
    }
}
