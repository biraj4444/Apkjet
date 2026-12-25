package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun APKJetSurfaceCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(10.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.8.sp
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    textColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun BuildStatusBadge(statusName: String) {
    val status = runCatching { BuildStatus.valueOf(statusName) }.getOrDefault(BuildStatus.IDLE)
    val (fg, bg) = when (status) {
        BuildStatus.SUCCESS -> StatusNew to StatusNewBg
        BuildStatus.FAILURE -> StatusDeleted to StatusDeletedBg
        BuildStatus.IN_PROGRESS, BuildStatus.QUEUED -> StatusRunning to StatusRunningBg
        BuildStatus.CANCELLED -> StatusUnchanged to StatusUnchangedBg
        BuildStatus.NEEDS_CONFIG -> StatusModified to StatusModifiedBg
        BuildStatus.IDLE -> StatusUnchanged to StatusUnchangedBg
    }
    StatusPill(label = status.displayName.uppercase(), textColor = fg, bgColor = bg)
}

@Composable
fun DiffStatusBadge(statusName: String) {
    val status = runCatching { FileDiffStatus.valueOf(statusName) }.getOrDefault(FileDiffStatus.UNCHANGED)
    val (fg, bg) = when (status) {
        FileDiffStatus.NEW -> StatusNew to StatusNewBg
        FileDiffStatus.MODIFIED -> StatusModified to StatusModifiedBg
        FileDiffStatus.DELETED -> StatusDeleted to StatusDeletedBg
        FileDiffStatus.CONFLICT -> StatusConflict to StatusConflictBg
        FileDiffStatus.RENAMED_CANDIDATE -> StatusRenamed to StatusRenamedBg
        FileDiffStatus.UNCHANGED -> StatusUnchanged to StatusUnchangedBg
    }
    StatusPill(label = status.label, textColor = fg, bgColor = bg)
}

@Composable
fun TestStatusBadge(statusName: String) {
    val status = runCatching { TestStatus.valueOf(statusName) }.getOrDefault(TestStatus.NOT_TESTED)
    val (fg, bg) = when (status) {
        TestStatus.PASSED -> StatusNew to StatusNewBg
        TestStatus.FAILED -> StatusDeleted to StatusDeletedBg
        TestStatus.NEEDS_MODIFICATION -> StatusConflict to StatusConflictBg
        TestStatus.TESTING -> StatusRunning to StatusRunningBg
        TestStatus.NOT_TESTED -> StatusUnchanged to StatusUnchangedBg
    }
    StatusPill(label = status.displayName.uppercase(), textColor = fg, bgColor = bg)
}

@Composable
fun QuickActionTile(
    icon: ImageVector,
    label: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 68.dp)
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun APKJetSubTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("top_bar_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Navigate back"
                )
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface
        )
    )
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String? = null,
    actionTag: String = "empty_action_button",
    onAction: (() -> Unit)? = null
) {
    APKJetSurfaceCard(
        backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(actionTag),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun projectTypeIcon(typeName: String): ImageVector {
    val type = runCatching { ProjectType.valueOf(typeName) }.getOrDefault(ProjectType.UNKNOWN)
    return when (type) {
        ProjectType.ANDROID_KOTLIN, ProjectType.ANDROID_JAVA -> Icons.Outlined.Android
        ProjectType.FLUTTER -> Icons.Outlined.FlutterDash
        ProjectType.REACT_NATIVE -> Icons.Outlined.PhoneAndroid
        ProjectType.HTML_WEB -> Icons.Outlined.Language
        ProjectType.PYTHON_ANDROID -> Icons.Outlined.Terminal
        ProjectType.UNKNOWN -> Icons.Outlined.Folder
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewProjectDialog(
    defaultCompileSdk: Int = 36,
    defaultTargetSdk: Int = 36,
    defaultMinSdk: Int = 24,
    onDismiss: () -> Unit,
    onCreate: (name: String, type: ProjectType, pkg: String, compileSdk: Int, targetSdk: Int, minSdk: Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var pkg by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(ProjectType.ANDROID_KOTLIN) }
    var compileSdk by remember { mutableStateOf(defaultCompileSdk.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        title = { Text("New Project", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Project name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_project_name_input")
                )
                OutlinedTextField(
                    value = pkg,
                    onValueChange = { pkg = it },
                    label = { Text("Package name (optional)") },
                    placeholder = { Text("com.example.myapp") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Project type", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        ProjectType.ANDROID_KOTLIN,
                        ProjectType.ANDROID_JAVA,
                        ProjectType.FLUTTER,
                        ProjectType.REACT_NATIVE,
                        ProjectType.HTML_WEB,
                        ProjectType.PYTHON_ANDROID
                    ).forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.shortLabel) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = compileSdk,
                    onValueChange = { compileSdk = it.filter(Char::isDigit).take(2) },
                    label = { Text("compileSdk / targetSdk") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sdk = compileSdk.toIntOrNull()?.coerceIn(24, 37) ?: 36
                    onCreate(name.trim(), selectedType, pkg.trim(), sdk, sdk, defaultMinSdk)
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_create_project_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

fun formatRelativeDate(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000}m ago"
        diff < 86_400_000 -> "${diff / 3_600_000}h ago"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestamp))
    }
}
