package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.androidbridge.ApkBridge
import com.example.data.*
import com.example.engine.TermuxCommandGenerator
import com.example.github.GhRepo
import com.example.ui.GitHubUiState
import com.example.ui.components.*
import com.example.ui.theme.*
import org.json.JSONArray
import java.util.UUID

// ---------------- AI CODING HUB ----------------
@Composable
fun AiCodingHubScreen(
    projects: List<ProjectEntity>,
    onBack: () -> Unit,
    onImportZipAsNew: (AiSourceTag) -> Unit,
    onImportDiffIntoProject: (String, AiSourceTag) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            APKJetSubTopBar(title = "AI Coding Hub", subtitle = "Claude AI · Google AI Studio", onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                APKJetSurfaceCard(backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Text("Recommended phone workflow", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "1. Open Claude AI or Google AI Studio in your browser.\n2. Generate or modify your project and download the ZIP.\n3. Return to APKJet and import it below.\n4. Review diffs safely without overwriting previous work.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                APKJetSurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Claude AI", style = MaterialTheme.typography.titleMedium)
                            Text("Write, refactor & debug Kotlin / Gradle / web code", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { ApkBridge.openUrl(context, ApkBridge.CLAUDE_AI_URL) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_claude_ai_button")
                        ) { Text("Open Claude") }
                        OutlinedButton(
                            onClick = { onImportZipAsNew(AiSourceTag.CLAUDE_AI) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Import ZIP") }
                    }
                }
            }
            item {
                APKJetSurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Code, null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Google AI Studio", style = MaterialTheme.typography.titleMedium)
                            Text("Generate full Android projects & download ZIP", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { ApkBridge.openUrl(context, ApkBridge.AI_STUDIO_URL) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_ai_studio_button")
                        ) { Text("Open AI Studio") }
                        OutlinedButton(
                            onClick = { onImportZipAsNew(AiSourceTag.GOOGLE_AI_STUDIO) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Import ZIP") }
                    }
                }
            }
            if (projects.isNotEmpty()) {
                item { SectionHeader(title = "Import updates into existing project") }
                items(projects, key = { it.id }) { proj ->
                    APKJetSurfaceCard {
                        Text(proj.name, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onImportDiffIntoProject(proj.id, AiSourceTag.CLAUDE_AI) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("From Claude") }
                            OutlinedButton(
                                onClick = { onImportDiffIntoProject(proj.id, AiSourceTag.GOOGLE_AI_STUDIO) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("From AI Studio") }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- GITHUB CONNECT & REPO BROWSER ----------------
@Composable
fun GitHubConnectScreen(
    prefs: AppPreferences,
    state: GitHubUiState,
    onBack: () -> Unit,
    onConnectToken: (String) -> Unit,
    onStartDeviceFlow: (String) -> Unit,
    onDisconnect: () -> Unit,
    onRefreshRepos: () -> Unit,
    onCloneRepo: (GhRepo, String) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var tokenInput by remember { mutableStateOf("") }
    var clientIdInput by remember(prefs.oauthClientId) { mutableStateOf(prefs.oauthClientId) }
    var mode by remember { mutableIntStateOf(0) } // 0 = Token, 1 = OAuth Device Flow

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            APKJetSubTopBar(
                title = "GitHub Integration",
                subtitle = if (state.isConnected) "Connected @${prefs.githubUsername}" else "OAuth Device Flow or PAT",
                onBack = onBack,
                actions = {
                    if (state.isConnected) {
                        IconButton(onClick = onRefreshRepos) { Icon(Icons.Outlined.Refresh, "Refresh repos") }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.isConnected) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Access Token") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp))
                        FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("OAuth Device Flow") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp))
                    }
                }
                item {
                    APKJetSurfaceCard {
                        if (mode == 0) {
                            Text("Personal Access Token (Encrypted)", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Minimal scopes: repo, workflow, read:user. Stored solely inside Android Keystore AES-256-GCM.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = tokenInput,
                                onValueChange = { tokenInput = it },
                                label = { Text("GitHub token") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("github_token_input")
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { ApkBridge.openUrl(context, ApkBridge.GITHUB_TOKEN_SETTINGS_URL) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("Create Token") }
                                Button(
                                    onClick = { onConnectToken(tokenInput) },
                                    enabled = !state.isLoading && tokenInput.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("github_connect_button")
                                ) { Text(if (state.isLoading) "Verifying…" else "Connect") }
                            }
                        } else {
                            Text("GitHub OAuth Device Flow", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Enter your GitHub OAuth App Client ID (with Device Flow enabled) to authorize without exposing a client secret.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = clientIdInput,
                                onValueChange = { clientIdInput = it },
                                label = { Text("OAuth Client ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { onStartDeviceFlow(clientIdInput) },
                                enabled = !state.isLoading && clientIdInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text("Start OAuth Flow") }

                            state.deviceCode?.let { dc ->
                                Spacer(Modifier.height(10.dp))
                                Surface(shape = RoundedCornerShape(8.dp), color = StatusRunningBg, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Enter code on GitHub:", style = MaterialTheme.typography.bodySmall, color = StatusRunning)
                                        Text(dc.userCode, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                                        Button(
                                            onClick = {
                                                ApkBridge.copyToClipboard(context, "GitHub Device Code", dc.userCode)
                                                ApkBridge.openUrl(context, dc.verificationUri)
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) { Text("Copy Code & Open GitHub") }
                                    }
                                }
                            }
                        }

                        state.error?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = StatusDeleted)
                        }
                    }
                }
            } else {
                item {
                    APKJetSurfaceCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("@${prefs.githubUsername.ifBlank { "GitHub User" }}", style = MaterialTheme.typography.titleMedium)
                                Text("${state.repos.size} repository(ies) loaded", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            OutlinedButton(
                                onClick = onDisconnect,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusDeleted),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Disconnect") }
                        }
                    }
                }
                item { SectionHeader(title = "Clone repository into APKJet") }
                items(state.repos, key = { it.id }) { repo ->
                    APKJetSurfaceCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(repo.fullName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${repo.defaultBranch} · ${if (repo.isPrivate) "Private" else "Public"} · ${repo.language.ifBlank { "Code" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { onCloneRepo(repo, repo.defaultBranch) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Clone") }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- TERMUX INTEGRATION HUB ----------------
@Composable
fun TermuxHubScreen(
    project: ProjectEntity?,
    onBack: () -> Unit,
    onExportZip: () -> Unit,
    onShowToast: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val termuxInstalled = remember { ApkBridge.isTermuxInstalled(context) }
    val commands = remember(project) {
        TermuxCommandGenerator.buildCommands(
            projectSlug = project?.slug ?: "my-apkjet-app",
            githubOwner = project?.githubOwner.orEmpty(),
            githubRepo = project?.githubRepo.orEmpty(),
            branch = project?.githubBranch ?: "main"
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            APKJetSubTopBar(
                title = "Termux & CLI",
                subtitle = project?.name ?: "Shared storage workflow",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                APKJetSurfaceCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (termuxInstalled) "Termux detected" else "Termux not installed", style = MaterialTheme.typography.titleMedium)
                            Text("Target path: ~/storage/shared/Documents/APKJet/", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = {
                                if (!ApkBridge.launchTermux(context)) {
                                    onShowToast("Install Termux (F-Droid / GitHub) to launch directly.")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Launch") }
                    }
                    if (project != null) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = onExportZip, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Icon(Icons.Outlined.Archive, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export Project ZIP to Shared Storage")
                        }
                    }
                }
            }
            item { SectionHeader(title = "Copyable commands") }
            items(commands, key = { it.id }) { cmd ->
                APKJetSurfaceCard(contentPadding = PaddingValues(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            StatusPill(cmd.category.uppercase(), TextSecondary, StatusUnchangedBg)
                            Spacer(Modifier.height(4.dp))
                            Text(cmd.title, style = MaterialTheme.typography.titleSmall)
                        }
                        IconButton(onClick = {
                            ApkBridge.copyToClipboard(context, cmd.title, cmd.command)
                            onShowToast("Copied ${cmd.title}")
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy command")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(BgCode, RoundedCornerShape(6.dp))
                            .horizontalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        Text(cmd.command, style = CodeTextStyle, color = StatusNew)
                    }
                }
            }
        }
    }
}

// ---------------- TESTING & BUG REPORT WORKSPACE ----------------
@Composable
fun TestingWorkspaceScreen(
    project: ProjectEntity,
    tests: List<TestRecordEntity>,
    downloads: List<ApkDownloadEntity>,
    onBack: () -> Unit,
    onSaveTest: (TestRecordEntity) -> Unit,
    onDeleteTest: (String) -> Unit,
    onOpenAiHub: () -> Unit,
    onShowToast: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var status by remember { mutableStateOf(TestStatus.TESTING) }
    var bugTitle by remember { mutableStateOf("") }
    var bugDesc by remember { mutableStateOf("") }
    var crashLog by remember { mutableStateOf("") }
    var screenshots by remember { mutableStateOf<List<String>>(emptyList()) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            screenshots = screenshots + uri.toString()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            APKJetSubTopBar(
                title = "Testing Workspace",
                subtitle = project.name,
                onBack = onBack,
                actions = {
                    if (project.packageName.isNotBlank()) {
                        IconButton(onClick = {
                            if (!ApkBridge.launchInstalledApp(context, project.packageName)) {
                                onShowToast("Install the APK first to launch ${project.packageName}")
                            }
                        }) {
                            Icon(Icons.Outlined.OpenInNew, contentDescription = "Open installed app")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // New Test / Bug Report Form
            item {
                APKJetSurfaceCard {
                    SectionHeader(title = "Record test result / bug report")
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TestStatus.entries.forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = { status = st },
                                label = { Text(st.displayName) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = bugTitle,
                        onValueChange = { bugTitle = it },
                        label = { Text("Summary / bug title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = bugDesc,
                        onValueChange = { bugDesc = it },
                        label = { Text("Notes / steps to reproduce") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = crashLog,
                        onValueChange = { crashLog = it },
                        label = { Text("Crash log (optional)") },
                        textStyle = CodeTextStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (screenshots.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            screenshots.forEach { uriStr ->
                                AsyncImage(
                                    model = uriStr,
                                    contentDescription = "Test screenshot attachment",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(6.dp))
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Image, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Screenshot")
                        }
                        Button(
                            onClick = {
                                val arr = JSONArray(screenshots)
                                onSaveTest(
                                    TestRecordEntity(
                                        id = UUID.randomUUID().toString(),
                                        projectId = project.id,
                                        apkDownloadId = downloads.firstOrNull()?.id,
                                        versionName = project.versionName,
                                        status = status.name,
                                        bugTitle = bugTitle.ifBlank { status.displayName },
                                        bugDescription = bugDesc,
                                        crashLog = crashLog,
                                        screenshotUrisJson = arr.toString()
                                    )
                                )
                                bugTitle = ""; bugDesc = ""; crashLog = ""; screenshots = emptyList()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_test_report_button")
                        ) { Text("Save Report") }
                    }
                }
            }

            // AI Feedback loop banner
            item {
                APKJetSurfaceCard(
                    onClick = onOpenAiHub,
                    backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    borderColor = MaterialTheme.colorScheme.outline
                ) {
                    Text("Fix Loop: Test → Report → AI Coding → Import Diff → Rebuild", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Tap to jump to Claude AI / Google AI Studio and import your fix safely.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            item { SectionHeader(title = "Testing history (${tests.size})") }
            if (tests.isEmpty()) {
                item {
                    EmptyStateCard(Icons.Outlined.FactCheck, "No test logs yet", "Record passes, failures, crash descriptions, and screenshots across app versions.")
                }
            } else {
                items(tests, key = { it.id }) { rec ->
                    APKJetSurfaceCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TestStatusBadge(rec.status)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("v${rec.versionName}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                IconButton(onClick = { onDeleteTest(rec.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, "Delete report", tint = StatusDeleted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Text(rec.bugTitle.ifBlank { "Test record" }, style = MaterialTheme.typography.titleSmall)
                        if (rec.bugDescription.isNotBlank()) {
                            Text(rec.bugDescription, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (rec.crashLog.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.fillMaxWidth().background(BgCode, RoundedCornerShape(6.dp)).padding(8.dp)) {
                                Text(rec.crashLog, style = CodeTextStyle, color = StatusDeleted, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
