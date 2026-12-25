package com.example.ui.screens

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
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun ProjectsScreen(
    projects: List<ProjectEntity>,
    onNewProject: () -> Unit,
    onImportZip: () -> Unit,
    onOpenGitHub: () -> Unit,
    onOpenProject: (String, Int) -> Unit,
    onImportChanges: (ProjectEntity) -> Unit,
    onOpenDiffReview: (ProjectEntity) -> Unit,
    onSaveSnapshot: (ProjectEntity) -> Unit,
    onPullChanges: (ProjectEntity) -> Unit,
    onBuildApk: (ProjectEntity) -> Unit,
    onOpenTesting: (ProjectEntity) -> Unit,
    onOpenTermux: (ProjectEntity) -> Unit,
    onDeleteProject: (ProjectEntity) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<String?>(null) }
    var projectToDelete by remember { mutableStateOf<ProjectEntity?>(null) }

    val filtered = remember(projects, searchQuery, selectedTypeFilter) {
        projects.filter { p ->
            val matchesQuery = searchQuery.isBlank() ||
                p.name.contains(searchQuery, true) ||
                p.githubRepo.contains(searchQuery, true) ||
                p.packageName.contains(searchQuery, true)
            val matchesType = selectedTypeFilter == null || p.projectType == selectedTypeFilter
            matchesQuery && matchesType
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header & Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Projects", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "${projects.size} workspace(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row {
                IconButton(
                    onClick = onImportZip,
                    modifier = Modifier.testTag("projects_import_zip_button")
                ) {
                    Icon(Icons.Outlined.FolderZip, contentDescription = "Import ZIP")
                }
                IconButton(
                    onClick = onOpenGitHub,
                    modifier = Modifier.testTag("projects_clone_github_button")
                ) {
                    Icon(Icons.Outlined.CloudDownload, contentDescription = "Clone from GitHub")
                }
                IconButton(
                    onClick = onNewProject,
                    modifier = Modifier.testTag("projects_new_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "New project")
                }
            }
        }

        // Search
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search name, repo, or package…") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("projects_search_input")
        )

        // Type Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedTypeFilter == null,
                onClick = { selectedTypeFilter = null },
                label = { Text("All") },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            listOf(
                ProjectType.ANDROID_KOTLIN,
                ProjectType.ANDROID_JAVA,
                ProjectType.FLUTTER,
                ProjectType.REACT_NATIVE,
                ProjectType.HTML_WEB,
                ProjectType.PYTHON_ANDROID
            ).forEach { type ->
                FilterChip(
                    selected = selectedTypeFilter == type.name,
                    onClick = { selectedTypeFilter = if (selectedTypeFilter == type.name) null else type.name },
                    label = { Text(type.shortLabel) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.FolderOpen,
                        title = if (projects.isEmpty()) "No projects yet" else "No matching projects",
                        description = if (projects.isEmpty()) {
                            "Create a scaffolded Android SDK 36 project, import a ZIP from Claude AI / Google AI Studio, or clone from GitHub."
                        } else {
                            "Try clearing your search or filter."
                        },
                        actionLabel = if (projects.isEmpty()) "Import ZIP" else "Clear Filters",
                        onAction = if (projects.isEmpty()) onImportZip else ({
                            searchQuery = ""
                            selectedTypeFilter = null
                        })
                    )
                }
            } else {
                items(filtered, key = { it.id }) { project ->
                    ProjectListCard(
                        project = project,
                        onOpen = { onOpenProject(project.id, 0) },
                        onImportChanges = { onImportChanges(project) },
                        onCompare = { onOpenDiffReview(project) },
                        onSaveSnapshot = { onSaveSnapshot(project) },
                        onCommitPush = { onOpenProject(project.id, 3) },
                        onPull = { onPullChanges(project) },
                        onBuildApk = { onBuildApk(project) },
                        onTest = { onOpenTesting(project) },
                        onTermux = { onOpenTermux(project) },
                        onDelete = { projectToDelete = project }
                    )
                }
            }
        }
    }

    projectToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Delete ${target.name}?") },
            text = {
                Text(
                    "This deletes local project files, snapshots, and build history from APKJet. Your GitHub repository is unaffected.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProject(target)
                        projectToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusDeleted, contentColor = OnAccent),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { projectToDelete = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ProjectListCard(
    project: ProjectEntity,
    onOpen: () -> Unit,
    onImportChanges: () -> Unit,
    onCompare: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onCommitPush: () -> Unit,
    onPull: () -> Unit,
    onBuildApk: () -> Unit,
    onTest: () -> Unit,
    onTermux: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val pType = runCatching { ProjectType.valueOf(project.projectType) }.getOrDefault(ProjectType.UNKNOWN)

    APKJetSurfaceCard(
        onClick = onOpen,
        modifier = Modifier.testTag("project_card_${project.slug}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = projectTypeIcon(project.projectType),
                            contentDescription = pType.displayName,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${pType.displayName} · SDK ${project.compileSdk}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Project actions")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    DropdownMenuItem(text = { Text("Open workspace") }, leadingIcon = { Icon(Icons.Outlined.FolderOpen, null) }, onClick = { menuExpanded = false; onOpen() })
                    DropdownMenuItem(text = { Text("Import changes (ZIP)") }, leadingIcon = { Icon(Icons.Outlined.FolderZip, null) }, onClick = { menuExpanded = false; onImportChanges() })
                    DropdownMenuItem(text = { Text("Compare diffs") }, leadingIcon = { Icon(Icons.Outlined.Difference, null) }, onClick = { menuExpanded = false; onCompare() })
                    DropdownMenuItem(text = { Text("Save snapshot") }, leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, null) }, onClick = { menuExpanded = false; onSaveSnapshot() })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    DropdownMenuItem(text = { Text("Commit & Push") }, leadingIcon = { Icon(Icons.Outlined.CloudUpload, null) }, onClick = { menuExpanded = false; onCommitPush() })
                    DropdownMenuItem(text = { Text("Pull & Compare") }, leadingIcon = { Icon(Icons.Outlined.CloudDownload, null) }, onClick = { menuExpanded = false; onPull() })
                    DropdownMenuItem(text = { Text("Build APK (SDK 36)") }, leadingIcon = { Icon(Icons.Outlined.RocketLaunch, null) }, onClick = { menuExpanded = false; onBuildApk() })
                    DropdownMenuItem(text = { Text("Test & Bug Reports") }, leadingIcon = { Icon(Icons.Outlined.BugReport, null) }, onClick = { menuExpanded = false; onTest() })
                    DropdownMenuItem(text = { Text("Termux commands") }, leadingIcon = { Icon(Icons.Outlined.Terminal, null) }, onClick = { menuExpanded = false; onTermux() })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    DropdownMenuItem(
                        text = { Text("Delete", color = StatusDeleted) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = StatusDeleted) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (project.githubRepo.isNotBlank()) "${project.githubOwner}/${project.githubRepo} (${project.githubBranch})"
                    else "Local only · ${project.fileCount} files (${ApkBridge.formatBytes(project.totalBytes)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Modified ${formatRelativeDate(project.lastModifiedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (project.pendingChangesCount > 0) {
                    StatusPill(
                        label = "${project.pendingChangesCount} PENDING",
                        textColor = StatusModified,
                        bgColor = StatusModifiedBg
                    )
                }
                BuildStatusBadge(project.lastBuildStatus)
            }
        }
    }
}
