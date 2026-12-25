package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.engine.FileDiffEngine
import com.example.ui.components.*
import com.example.ui.theme.*
import java.io.File

@Composable
fun DiffReviewScreen(
    project: ProjectEntity,
    changes: List<PendingChangeEntity>,
    onBack: () -> Unit,
    onSetResolution: (PendingChangeEntity, DiffResolution) -> Unit,
    onSetAll: (DiffResolution) -> Unit,
    onSaveMerge: (PendingChangeEntity, String) -> Unit,
    onApplySelected: () -> Unit,
    onDiscard: () -> Unit
) {
    BackHandler(onBack = onBack)

    var filterStatus by remember { mutableStateOf<String?>(null) }
    var inspectItem by remember { mutableStateOf<PendingChangeEntity?>(null) }
    var mergeItem by remember { mutableStateOf<PendingChangeEntity?>(null) }

    val counts = remember(changes) { changes.groupingBy { it.status }.eachCount() }
    val selectedCount = remember(changes) {
        changes.count {
            it.status != FileDiffStatus.UNCHANGED.name &&
                (it.resolution == DiffResolution.ACCEPTED.name || it.resolution == DiffResolution.MERGED.name)
        }
    }
    val visible = remember(changes, filterStatus) {
        changes.filter {
            if (filterStatus == null) it.status != FileDiffStatus.UNCHANGED.name
            else it.status == filterStatus
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            APKJetSubTopBar(
                title = "Review Changes",
                subtitle = "${project.name} · $selectedCount selected to apply",
                onBack = onBack,
                actions = {
                    TextButton(onClick = onDiscard, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Discard", color = StatusDeleted)
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSetAll(DiffResolution.ACCEPTED) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Accept All") }
                    Button(
                        onClick = onApplySelected,
                        enabled = selectedCount > 0,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("diff_apply_selected_button")
                    ) {
                        Text("Apply ($selectedCount) + Backup")
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Status filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = filterStatus == null,
                    onClick = { filterStatus = null },
                    label = { Text("Changed") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                listOf(
                    FileDiffStatus.CONFLICT,
                    FileDiffStatus.NEW,
                    FileDiffStatus.MODIFIED,
                    FileDiffStatus.DELETED,
                    FileDiffStatus.RENAMED_CANDIDATE,
                    FileDiffStatus.UNCHANGED
                ).forEach { st ->
                    val count = counts[st.name] ?: 0
                    if (count > 0) {
                        FilterChip(
                            selected = filterStatus == st.name,
                            onClick = { filterStatus = st.name },
                            label = { Text("${st.label} ($count)") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (visible.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.CheckCircle,
                            title = "No files in this filter",
                            description = "All staged files match the existing project or are under a different status tab."
                        )
                    }
                } else {
                    items(visible, key = { it.id }) { ch ->
                        APKJetSurfaceCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DiffStatusBadge(ch.status)
                                if (ch.addedLines > 0 || ch.removedLines > 0) {
                                    Text(
                                        text = "+${ch.addedLines} / -${ch.removedLines}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(ch.relativePath, style = MaterialTheme.typography.titleSmall)
                            if (!ch.oldRelativePath.isNullOrBlank()) {
                                Text("from ${ch.oldRelativePath}", style = MaterialTheme.typography.labelSmall, color = StatusRenamed)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (ch.status != FileDiffStatus.UNCHANGED.name) {
                                    FilterChip(
                                        selected = ch.resolution == DiffResolution.ACCEPTED.name,
                                        onClick = { onSetResolution(ch, DiffResolution.ACCEPTED) },
                                        label = { Text(if (ch.status == FileDiffStatus.RENAMED_CANDIDATE.name) "Confirm" else "Accept") },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                    FilterChip(
                                        selected = ch.resolution == DiffResolution.REJECTED.name,
                                        onClick = { onSetResolution(ch, DiffResolution.REJECTED) },
                                        label = { Text("Keep Local") },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                                TextButton(onClick = { inspectItem = ch }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text("Diff")
                                }
                                if (ch.status == FileDiffStatus.CONFLICT.name || ch.status == FileDiffStatus.MODIFIED.name) {
                                    TextButton(onClick = { mergeItem = ch }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("Merge")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Unified Diff Dialog
    inspectItem?.let { ch ->
        AlertDialog(
            onDismissRequest = { inspectItem = null },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text(ch.relativePath.substringAfterLast('/'), style = MaterialTheme.typography.titleMedium) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .background(BgCode, RoundedCornerShape(8.dp))
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Column {
                        ch.unifiedDiffPreview.ifBlank { "Identical file content." }.lines().forEach { line ->
                            val color = when {
                                line.startsWith("+") -> StatusNew
                                line.startsWith("-") -> StatusDeleted
                                else -> TextSecondary
                            }
                            Text(line, style = CodeTextStyle, color = color)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectItem = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close") }
            }
        )
    }

    // Manual Conflict / Merge Dialog
    mergeItem?.let { ch ->
        val localText = remember(ch) { FileDiffEngine.readTextSafe(File(project.localPath, ch.relativePath)) }
        val incomingText = remember(ch) { ch.stagedFilePath?.let { FileDiffEngine.readTextSafe(File(it)) }.orEmpty() }
        var draft by remember(ch) { mutableStateOf(incomingText.ifBlank { localText }) }

        AlertDialog(
            onDismissRequest = { mergeItem = null },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Merge ${ch.relativePath.substringAfterLast('/')}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { draft = localText }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text("Use Local")
                        }
                        OutlinedButton(onClick = { draft = incomingText }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text("Use Incoming")
                        }
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        textStyle = CodeTextStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 300.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveMerge(ch, draft)
                        mergeItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Save Merge") }
            },
            dismissButton = {
                TextButton(onClick = { mergeItem = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun FileViewerScreen(
    project: ProjectEntity,
    relativePath: String,
    initialContent: String,
    onBack: () -> Unit,
    onSave: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    var isEditing by remember { mutableStateOf(false) }
    var text by remember(relativePath, initialContent) { mutableStateOf(initialContent) }
    val lines = remember(text) { text.lines() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            APKJetSubTopBar(
                title = relativePath.substringAfterLast('/'),
                subtitle = relativePath,
                onBack = onBack,
                actions = {
                    if (isEditing) {
                        TextButton(
                            onClick = {
                                onSave(text)
                                isEditing = false
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Save", color = StatusNew) }
                    } else {
                        IconButton(onClick = { isEditing = true }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit file")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(BgCode)
        ) {
            if (isEditing) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = CodeTextStyle.copy(color = TextPrimary),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(rememberScrollState()),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    items(lines.size) { index ->
                        Row(modifier = Modifier.padding(vertical = 1.dp)) {
                            Text(
                                text = "%4d  ".format(index + 1),
                                style = CodeTextStyle,
                                color = TextMuted
                            )
                            Text(
                                text = lines[index],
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
