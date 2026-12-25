package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.androidbridge.ApkBridge
import com.example.data.*
import com.example.engine.WorkflowAdapterGenerator
import com.example.ui.GitHubUiState
import com.example.ui.components.*
import com.example.ui.theme.*
import java.io.File

@Composable
fun ProjectWorkspaceScreen(
    project: ProjectEntity,
    initialTab: Int,
    files: List<String>,
    snapshots: List<SnapshotEntity>,
    pendingChanges: List<PendingChangeEntity>,
    builds: List<BuildRecordEntity>,
    tests: List<TestRecordEntity>,
    gitHubState: GitHubUiState,
    onBack: () -> Unit,
    onOpenFile: (String) -> Unit,
    onImportZipChanges: () -> Unit,
    onImportSingleFile: () -> Unit,
    onOpenDiffReview: () -> Unit,
    onSaveSnapshot: (String) -> Unit,
    onRestoreSnapshot: (SnapshotEntity) -> Unit,
    onGenerateWorkflow: () -> Unit,
    onBuildApk: () -> Unit,
    onExportZip: () -> Unit,
    onOpenTermux: () -> Unit,
    onOpenTesting: () -> Unit,
    onOpenGitHubConnect: () -> Unit,
    onRefreshRepos: () -> Unit,
    onLoadBranches: (String, String) -> Unit,
    onLoadCommits: (String, String, String) -> Unit,
    onLinkRepo: (com.example.github.GhRepo, String) -> Unit,
    onCreateBranch: (String) -> Unit,
    onPullChanges: () -> Unit,
    onPushFiles: (String, List<String>) -> Unit
) {
    BackHandler(onBack = onBack)

    val tabs = listOf("Overview", "Files", "Changes", "Git", "Snapshots", "Builds")
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }
    var fileSearch by remember { mutableStateOf("") }
    var snapshotDialog by remember { mutableStateOf(false) }
    var newSnapLabel by remember { mutableStateOf("") }
    var commitMessage by remember { mutableStateOf("") }
    var branchNameInput by remember { mutableStateOf("") }
    var showPushDialog by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    val actionableChanges = pendingChanges.count { it.status != FileDiffStatus.UNCHANGED.name }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            APKJetSubTopBar(
                title = project.name,
                subtitle = "${project.detectedLanguage} · ${project.githubBranch.ifBlank { "local" }} · SDK ${project.compileSdk}",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onImportZipChanges, modifier = Modifier.testTag("ws_import_changes")) {
                        Icon(Icons.Outlined.FolderZip, contentDescription = "Import ZIP changes")
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "Workspace actions")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            DropdownMenuItem(text = { Text("Import single file") }, leadingIcon = { Icon(Icons.Outlined.UploadFile, null) }, onClick = { showMenu = false; onImportSingleFile() })
                            DropdownMenuItem(text = { Text("Save snapshot") }, leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, null) }, onClick = { showMenu = false; snapshotDialog = true })
                            DropdownMenuItem(text = { Text("Build APK") }, leadingIcon = { Icon(Icons.Outlined.RocketLaunch, null) }, onClick = { showMenu = false; onBuildApk() })
                            DropdownMenuItem(text = { Text("Testing workspace") }, leadingIcon = { Icon(Icons.Outlined.BugReport, null) }, onClick = { showMenu = false; onOpenTesting() })
                            DropdownMenuItem(text = { Text("Export ZIP") }, leadingIcon = { Icon(Icons.Outlined.Archive, null) }, onClick = { showMenu = false; onExportZip() })
                            DropdownMenuItem(text = { Text("Termux commands") }, leadingIcon = { Icon(Icons.Outlined.Terminal, null) }, onClick = { showMenu = false; onOpenTermux() })
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Compact scrollable tab strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    val badge = if (idx == 2 && actionableChanges > 0) " ($actionableChanges)" else ""
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = {
                            selectedTab = idx
                            if (idx == 3 && project.githubRepo.isNotBlank() && gitHubState.isConnected) {
                                onLoadBranches(project.githubOwner, project.githubRepo)
                                onLoadCommits(project.githubOwner, project.githubRepo, project.githubBranch)
                            }
                        },
                        label = { Text("$label$badge") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            when (selectedTab) {
                0 -> { // Overview
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            APKJetSurfaceCard {
                                SectionHeader(title = "Project metadata")
                                Spacer(Modifier.height(8.dp))
                                MetaRow("Type", runCatching { ProjectType.valueOf(project.projectType).displayName }.getOrDefault(project.projectType))
                                MetaRow("Build system", project.buildSystem)
                                MetaRow("Package", project.packageName.ifBlank { "Not detected" })
                                MetaRow("Version", "${project.versionName} (${project.versionCode})")
                                MetaRow("Android SDK", "compile ${project.compileSdk} · target ${project.targetSdk} · min ${project.minSdk}")
                                MetaRow("Files", "${project.fileCount} (${ApkBridge.formatBytes(project.totalBytes)})")
                                MetaRow("Source", runCatching { AiSourceTag.valueOf(project.aiSourceTag).displayName }.getOrDefault(project.aiSourceTag))
                                MetaRow("CI Workflow", if (project.hasWorkflowFile) "Present" else "Missing")
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                QuickActionTile(Icons.Outlined.FolderZip, "Import Diff", "ws_qa_import", Modifier.weight(1f), onImportZipChanges)
                                QuickActionTile(Icons.Outlined.RocketLaunch, "Build APK", "ws_qa_build", Modifier.weight(1f), onBuildApk)
                                QuickActionTile(Icons.Outlined.BugReport, "Test (${tests.size})", "ws_qa_test", Modifier.weight(1f), onOpenTesting)
                            }
                        }
                        if (!project.hasWorkflowFile) {
                            item {
                                APKJetSurfaceCard(backgroundColor = StatusModifiedBg, borderColor = StatusModified.copy(alpha = 0.5f)) {
                                    Text("Workflow file missing", style = MaterialTheme.typography.titleSmall, color = StatusModified)
                                    Text(
                                        "Generate ${WorkflowAdapterGenerator.WORKFLOW_PATH} for Android SDK ${project.compileSdk} remote builds.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Button(
                                        onClick = onGenerateWorkflow,
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) { Text("Generate Workflow YAML") }
                                }
                            }
                        }
                        item {
                            APKJetSurfaceCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Latest build", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.height(4.dp))
                                        BuildStatusBadge(project.lastBuildStatus)
                                    }
                                    TextButton(onClick = onOpenTermux, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("Termux Path")
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> { // Files Explorer
                    val filteredFiles = remember(files, fileSearch) {
                        if (fileSearch.isBlank()) files else files.filter { it.contains(fileSearch, true) }
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        OutlinedTextField(
                            value = fileSearch,
                            onValueChange = { fileSearch = it },
                            placeholder = { Text("Filter ${files.size} files…") },
                            leadingIcon = { Icon(Icons.Outlined.Search, null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredFiles, key = { it }) { rel ->
                                val f = File(project.localPath, rel)
                                APKJetSurfaceCard(
                                    onClick = { onOpenFile(rel) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Outlined.Description, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(rel.substringAfterLast('/'), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(rel, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(ApkBridge.formatBytes(f.length()), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> { // Changes / Diff Queue
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onImportZipChanges,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.FolderZip, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Import ZIP Diff")
                                }
                                OutlinedButton(
                                    onClick = onImportSingleFile,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.UploadFile, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Single File")
                                }
                            }
                        }
                        if (pendingChanges.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Outlined.Difference,
                                    title = "No pending import changes",
                                    description = "Import an updated ZIP from Claude AI or Google AI Studio, or pull from GitHub. APKJet compares every file with SHA-256 hashes before modifying anything."
                                )
                            }
                        } else {
                            item {
                                APKJetSurfaceCard(
                                    onClick = onOpenDiffReview,
                                    backgroundColor = StatusModifiedBg,
                                    borderColor = StatusModified.copy(alpha = 0.5f)
                                ) {
                                    Text("$actionableChanges change(s) ready for review", style = MaterialTheme.typography.titleMedium, color = StatusModified)
                                    Text("Tap to inspect unified diffs, resolve conflicts, confirm renames, and apply safely.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(8.dp))
                                    Button(
                                        onClick = onOpenDiffReview,
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) { Text("Review & Merge Diffs") }
                                }
                            }
                        }
                    }
                }

                3 -> { // Git Sync
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!gitHubState.isConnected) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Outlined.CloudOff,
                                    title = "GitHub not connected",
                                    description = "Connect GitHub via OAuth Device Flow or personal access token to sync repositories, branches, commits, and Actions builds.",
                                    actionLabel = "Connect GitHub",
                                    onAction = onOpenGitHubConnect
                                )
                            }
                        } else {
                            if (project.githubRepo.isNotBlank()) {
                                item {
                                    APKJetSurfaceCard {
                                        Text("${project.githubOwner}/${project.githubRepo}", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Branch: ${project.githubBranch} · HEAD ${project.lastSyncedSha.take(7).ifBlank { "untracked" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = onPullChanges,
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) { Text("Pull & Diff") }
                                            Button(
                                                onClick = { showPushDialog = true },
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) { Text("Commit & Push") }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedTextField(
                                                value = branchNameInput,
                                                onValueChange = { branchNameInput = it },
                                                placeholder = { Text("new-branch-name") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedButton(
                                                onClick = {
                                                    if (branchNameInput.isNotBlank()) {
                                                        onCreateBranch(branchNameInput)
                                                        branchNameInput = ""
                                                    }
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) { Text("Branch") }
                                        }
                                    }
                                }
                                if (gitHubState.commits.isNotEmpty()) {
                                    item { SectionHeader(title = "Commit history") }
                                    items(gitHubState.commits.take(10), key = { it.sha }) { c ->
                                        APKJetSurfaceCard(contentPadding = PaddingValues(12.dp)) {
                                            Text(c.message, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text("${c.sha.take(7)} · ${c.author}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                        }
                                    }
                                }
                            } else {
                                item {
                                    SectionHeader(title = "Link a GitHub repository", actionLabel = "Refresh", onAction = onRefreshRepos)
                                }
                                items(gitHubState.repos.take(20), key = { it.id }) { repo ->
                                    APKJetSurfaceCard(onClick = { onLinkRepo(repo, repo.defaultBranch) }) {
                                        Text(repo.fullName, style = MaterialTheme.typography.titleSmall)
                                        Text("${repo.defaultBranch} · ${repo.language.ifBlank { "Mixed" }}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> { // Snapshots
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Button(
                                onClick = { snapshotDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.BookmarkAdd, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save Recovery Snapshot")
                            }
                        }
                        if (snapshots.isEmpty()) {
                            item {
                                EmptyStateCard(Icons.Outlined.History, "No snapshots yet", "APKJet auto-saves snapshots before applying imported changes or restoring older points.")
                            }
                        } else {
                            items(snapshots, key = { it.id }) { snap ->
                                APKJetSurfaceCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(snap.label, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${snap.sourceTag} · ${snap.fileCount} files · ${ApkBridge.formatBytes(snap.totalBytes)} · ${formatRelativeDate(snap.createdAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(
                                            onClick = { onRestoreSnapshot(snap) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) { Text("Restore") }
                                    }
                                }
                            }
                        }
                    }
                }

                5 -> { // Builds history
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Button(
                                onClick = onBuildApk,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text("Open Remote SDK 36 Builder") }
                        }
                        if (builds.isEmpty()) {
                            item {
                                EmptyStateCard(Icons.Outlined.RocketLaunch, "No builds recorded", "Trigger a GitHub Actions build to see runs and downloadable APKs here.")
                            }
                        } else {
                            items(builds, key = { it.id }) { rec ->
                                APKJetSurfaceCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${rec.workflowName} · ${rec.branch}", style = MaterialTheme.typography.titleSmall)
                                            Text("${rec.commitSha} · SDK ${rec.sdkVersion} · ${rec.gradleTask}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                        }
                                        BuildStatusBadge(rec.status)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (snapshotDialog) {
        AlertDialog(
            onDismissRequest = { snapshotDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Save Recovery Snapshot") },
            text = {
                OutlinedTextField(
                    value = newSnapLabel,
                    onValueChange = { newSnapLabel = it },
                    label = { Text("Snapshot label") },
                    placeholder = { Text("Before Claude UI update") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveSnapshot(newSnapLabel.ifBlank { "Manual snapshot" })
                        newSnapLabel = ""
                        snapshotDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { snapshotDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        )
    }

    if (showPushDialog) {
        AlertDialog(
            onDismissRequest = { showPushDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Commit & Push (${files.size} files)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Target: ${project.githubOwner}/${project.githubRepo} (${project.githubBranch})\nProtected by fast-forward SHA check.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = commitMessage,
                        onValueChange = { commitMessage = it },
                        label = { Text("Commit message") },
                        placeholder = { Text("Update source from APKJet") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        files.take(6).joinToString("\n") + if (files.size > 6) "\n…and ${files.size - 6} more" else "",
                        style = CodeTextStyle,
                        color = TextMuted
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPushFiles(commitMessage.ifBlank { "Update from APKJet" }, files)
                        commitMessage = ""
                        showPushDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Push") }
            },
            dismissButton = {
                TextButton(onClick = { showPushDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
