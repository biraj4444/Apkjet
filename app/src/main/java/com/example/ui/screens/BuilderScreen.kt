package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.androidbridge.ApkBridge
import com.example.data.*
import com.example.github.GhArtifact
import com.example.github.GhWorkflowRun
import com.example.ui.BuilderUiState
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun BuilderScreen(
    projects: List<ProjectEntity>,
    builds: List<BuildRecordEntity>,
    builderState: BuilderUiState,
    githubConnected: Boolean,
    onSelectProject: (ProjectEntity) -> Unit,
    onUpdateConfig: (BuildType?, Int?, Int?, Int?, String?, String?) -> Unit,
    onPushWorkflow: (ProjectEntity) -> Unit,
    onTriggerBuild: (ProjectEntity) -> Unit,
    onRefreshRuns: (ProjectEntity) -> Unit,
    onInspectRun: (ProjectEntity, GhWorkflowRun) -> Unit,
    onDownloadArtifact: (ProjectEntity, GhWorkflowRun, GhArtifact) -> Unit,
    onOpenGitHubConnect: () -> Unit,
    onOpenProjectGit: (String) -> Unit
) {
    val context = LocalContext.current
    val selectedProject = projects.firstOrNull { it.id == builderState.selectedProjectId }
        ?: projects.firstOrNull()
    var showLogs by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Remote APK Builder", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "GitHub Actions · Ubuntu Linux Runner · SDK ${builderState.compileSdk}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selectedProject != null && githubConnected && selectedProject.githubRepo.isNotBlank()) {
                    IconButton(
                        onClick = { onRefreshRuns(selectedProject) },
                        modifier = Modifier.testTag("builder_refresh_runs")
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh runs")
                    }
                }
            }
        }

        if (!githubConnected) {
            item {
                APKJetSurfaceCard(
                    backgroundColor = StatusModifiedBg,
                    borderColor = StatusModified.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("GitHub required for remote builds", style = MaterialTheme.typography.titleSmall, color = StatusModified)
                            Text(
                                "Connect GitHub to push SDK 36 workflows, trigger runners, monitor real logs, and download APKs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onOpenGitHubConnect,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("builder_connect_github_button")
                        ) { Text("Connect") }
                    }
                }
            }
        }

        if (projects.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.RocketLaunch,
                    title = "No project selected",
                    description = "Create, import a ZIP, or clone a GitHub repository in Projects first to configure remote SDK 36 builds."
                )
            }
        } else {
            // Project Selector Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(title = "1. Select project")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        projects.forEach { proj ->
                            FilterChip(
                                selected = selectedProject?.id == proj.id,
                                onClick = { onSelectProject(proj) },
                                label = { Text(proj.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(projectTypeIcon(proj.projectType), null, Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            if (selectedProject != null) {
                // Linked Repository status
                item {
                    APKJetSurfaceCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("REPOSITORY & BRANCH", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                if (selectedProject.githubRepo.isNotBlank()) {
                                    Text(
                                        "${selectedProject.githubOwner}/${selectedProject.githubRepo}",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        "Branch: ${selectedProject.githubBranch} · ${selectedProject.buildSystem}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text("No GitHub repository linked", style = MaterialTheme.typography.titleSmall, color = StatusModified)
                                    Text(
                                        "Link a repo to trigger remote GitHub Actions builds.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(
                                onClick = { onOpenProjectGit(selectedProject.id) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text(if (selectedProject.githubRepo.isNotBlank()) "Manage" else "Link Repo") }
                        }
                    }
                }

                // Build Configuration Card
                item {
                    APKJetSurfaceCard {
                        SectionHeader(title = "2. Build configuration")
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BuildType.entries.forEach { bt ->
                                FilterChip(
                                    selected = builderState.buildType == bt,
                                    onClick = { onUpdateConfig(bt, null, null, null, null, null) },
                                    label = {
                                        Text(
                                            when (bt) {
                                                BuildType.DEBUG_APK -> "Debug APK"
                                                BuildType.RELEASE_APK -> "Release APK"
                                                BuildType.AAB -> "AAB"
                                            },
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = builderState.compileSdk.toString(),
                                onValueChange = { it.toIntOrNull()?.let { sdk -> onUpdateConfig(null, sdk, null, null, null, null) } },
                                label = { Text("compileSdk") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = builderState.targetSdk.toString(),
                                onValueChange = { it.toIntOrNull()?.let { sdk -> onUpdateConfig(null, null, sdk, null, null, null) } },
                                label = { Text("targetSdk") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = builderState.javaVersion,
                                onValueChange = { onUpdateConfig(null, null, null, null, it.take(2), null) },
                                label = { Text("JDK") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = builderState.gradleTask,
                            onValueChange = { onUpdateConfig(null, null, null, null, null, it) },
                            label = { Text("Gradle task") },
                            singleLine = true,
                            textStyle = CodeTextStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (builderState.buildType != BuildType.DEBUG_APK) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = StatusModifiedBg,
                                border = BorderStroke(1.dp, StatusModified.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    "Release signing uses GitHub Actions Secrets only (ANDROID_KEYSTORE_BASE64, ANDROID_STORE_PASSWORD, ANDROID_KEY_PASSWORD, ANDROID_KEY_ALIAS). Keys are never logged or committed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusModified,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPushWorkflow(selectedProject) },
                                enabled = githubConnected && selectedProject.githubRepo.isNotBlank() && !builderState.isDispatching,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("builder_push_workflow_button")
                            ) {
                                Icon(Icons.Outlined.Code, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Push Workflow", maxLines = 1)
                            }
                            Button(
                                onClick = { onTriggerBuild(selectedProject) },
                                enabled = githubConnected && selectedProject.githubRepo.isNotBlank() && !builderState.isDispatching,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("builder_run_build_button")
                            ) {
                                if (builderState.isDispatching) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                } else {
                                    Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Build APK", maxLines = 1)
                            }
                        }

                        builderState.lastError?.let { err ->
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = StatusDeletedBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusDeleted,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }

                // Real GitHub Actions Workflow Runs
                item {
                    SectionHeader(
                        title = "3. GitHub Actions Runs",
                        actionLabel = if (builderState.isPolling) "Polling…" else "Refresh",
                        onAction = { onRefreshRuns(selectedProject) }
                    )
                }

                if (builderState.activeRuns.isEmpty()) {
                    item {
                        APKJetSurfaceCard(backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Text(
                                text = "No remote workflow runs loaded yet. Push the SDK ${builderState.compileSdk} workflow and tap Build APK, or hit Refresh to inspect existing runs on GitHub.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(builderState.activeRuns, key = { it.id }) { run ->
                        val isSelected = builderState.selectedRun?.id == run.id
                        APKJetSurfaceCard(
                            onClick = { onInspectRun(selectedProject, run) },
                            borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${run.name} #${run.runNumber}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${run.headBranch} · ${run.headSha.take(7)} · Run ${run.id}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val mapped = when (run.status) {
                                    "queued", "waiting" -> BuildStatus.QUEUED.name
                                    "in_progress" -> BuildStatus.IN_PROGRESS.name
                                    "completed" -> when (run.conclusion) {
                                        "success" -> BuildStatus.SUCCESS.name
                                        "cancelled" -> BuildStatus.CANCELLED.name
                                        else -> BuildStatus.FAILURE.name
                                    }
                                    else -> BuildStatus.IDLE.name
                                }
                                BuildStatusBadge(mapped)
                            }
                        }
                    }
                }

                // Selected Run Job Steps, Artifacts & Logs
                builderState.selectedRun?.let { selRun ->
                    item {
                        APKJetSurfaceCard(backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Run #${selRun.runNumber} Details", style = MaterialTheme.typography.titleMedium)
                                TextButton(
                                    onClick = { ApkBridge.openUrl(context, selRun.htmlUrl) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("Open GitHub") }
                            }

                            if (builderState.isLoadingDetails) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            } else {
                                // Job Steps
                                builderState.selectedRunJobs.forEach { job ->
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Job: ${job.name}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    job.steps.forEach { step ->
                                        val (color, icon) = when {
                                            step.conclusion == "success" -> StatusNew to Icons.Outlined.CheckCircle
                                            step.conclusion == "failure" -> StatusDeleted to Icons.Outlined.ErrorOutline
                                            step.status == "in_progress" -> StatusRunning to Icons.Outlined.Autorenew
                                            else -> TextMuted to Icons.Outlined.RadioButtonUnchecked
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
                                            Text(
                                                text = "${step.number}. ${step.name}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (step.conclusion == "failure") StatusDeleted else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Artifacts
                                if (builderState.selectedRunArtifacts.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                    Spacer(Modifier.height(8.dp))
                                    Text("Artifacts (APK / AAB)", style = MaterialTheme.typography.labelMedium)
                                    Spacer(Modifier.height(6.dp))
                                    builderState.selectedRunArtifacts.forEach { artifact ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 3.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(artifact.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(
                                                        "${ApkBridge.formatBytes(artifact.sizeInBytes)}${if (artifact.expired) " · Expired" else ""}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Button(
                                                    onClick = { onDownloadArtifact(selectedProject, selRun, artifact) },
                                                    enabled = !artifact.expired && builderState.downloadingArtifactId == null,
                                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    if (builderState.downloadingArtifactId == artifact.id) {
                                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                                    } else {
                                                        Icon(Icons.Outlined.Download, null, Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Get APK")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Logs toggle
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { showLogs = !showLogs },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(if (showLogs) "Hide Build Logs" else "View Build Logs")
                                }
                                if (showLogs && builderState.selectedRunLogs.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 280.dp)
                                            .background(BgCode, RoundedCornerShape(8.dp))
                                            .horizontalScroll(rememberScrollState())
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = builderState.selectedRunLogs.takeLast(12_000),
                                            style = CodeTextStyle,
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Local Build History
        if (builds.isNotEmpty()) {
            item { SectionHeader(title = "Build history") }
            items(builds.take(10), key = { it.id }) { rec ->
                APKJetSurfaceCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${rec.projectName} · SDK ${rec.sdkVersion}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${rec.branch} · ${rec.commitSha.take(7)} · ${rec.gradleTask}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BuildStatusBadge(rec.status)
                    }
                }
            }
        }
    }
}
