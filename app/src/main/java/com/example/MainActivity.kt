package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.ui.APKJetViewModel
import com.example.ui.AppScreen
import com.example.ui.RootTab
import com.example.ui.components.NewProjectDialog
import com.example.ui.screens.*
import com.example.ui.theme.APKJetTheme
import java.io.File

class MainActivity : ComponentActivity() {
    private val viewModel: APKJetViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )
        handleIncomingZipIntent(intent)
        setContent {
            val prefs by viewModel.prefs.collectAsStateWithLifecycle()
            APKJetTheme(darkTheme = prefs.darkTheme) {
                APKJetRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingZipIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    private fun handleIncomingZipIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (intent.action == Intent.ACTION_VIEW) {
            viewModel.importZipAsNewProject(data, null, AiSourceTag.LOCAL_ZIP)
        }
    }
}

private data class NavItem(
    val tab: RootTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val rootNavItems = listOf(
    NavItem(RootTab.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    NavItem(RootTab.PROJECTS, "Projects", Icons.Filled.Folder, Icons.Outlined.FolderOpen, "nav_projects"),
    NavItem(RootTab.BUILDER, "Builder", Icons.Filled.RocketLaunch, Icons.Outlined.RocketLaunch, "nav_builder"),
    NavItem(RootTab.DOWNLOADS, "Downloads", Icons.Filled.Download, Icons.Outlined.Download, "nav_downloads"),
    NavItem(RootTab.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
private fun APKJetRoot(viewModel: APKJetViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val builds by viewModel.builds.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val allTests by viewModel.allTests.collectAsStateWithLifecycle()
    val builderState by viewModel.builderState.collectAsStateWithLifecycle()
    val gitHubState by viewModel.gitHubState.collectAsStateWithLifecycle()
    val storageBytes by viewModel.storageBytes.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val toastMsg by viewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMsg) {
        toastMsg?.let {
            snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Short)
            viewModel.clearToast()
        }
    }

    // Dialog & pending SAF launcher states
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var pendingZipTargetProjectId by remember { mutableStateOf<String?>(null) }
    var pendingZipAiSource by remember { mutableStateOf(AiSourceTag.LOCAL_ZIP) }
    var pendingSingleFileProjectId by remember { mutableStateOf<String?>(null) }
    var pendingSingleFileUri by remember { mutableStateOf<Uri?>(null) }
    var singleFileTargetPath by remember { mutableStateOf("") }
    var pendingExportProjectId by remember { mutableStateOf<String?>(null) }
    var snapshotPromptProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var snapshotPromptLabel by remember { mutableStateOf("") }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val targetId = pendingZipTargetProjectId
            if (targetId != null) {
                viewModel.importZipChangesForDiff(targetId, uri, pendingZipAiSource)
            } else {
                viewModel.importZipAsNewProject(uri, null, pendingZipAiSource)
            }
        }
        pendingZipTargetProjectId = null
    }

    val singleFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && pendingSingleFileProjectId != null) {
            pendingSingleFileUri = uri
            singleFileTargetPath = "app/src/main/java/"
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val pid = pendingExportProjectId
        if (uri != null && pid != null) {
            viewModel.exportProjectZip(pid, uri)
        }
        pendingExportProjectId = null
    }

    fun launchZipImport(targetProjectId: String? = null, source: AiSourceTag = AiSourceTag.LOCAL_ZIP) {
        pendingZipTargetProjectId = targetProjectId
        pendingZipAiSource = source
        zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val isWideScreen = maxWidth >= 840.dp
        val isRootScreen = currentScreen is AppScreen.Root
        val activeRootTab = (currentScreen as? AppScreen.Root)?.tab ?: RootTab.HOME

        Row(modifier = Modifier.fillMaxSize()) {
            // Adaptive NavigationRail on tablets / foldables
            if (isWideScreen && isRootScreen) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Spacer(Modifier.height(12.dp))
                    rootNavItems.forEach { item ->
                        val selected = activeRootTab == item.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectRootTab(item.tab) },
                            icon = { Icon(if (selected) item.selectedIcon else item.unselectedIcon, item.label) },
                            label = { Text(item.label, maxLines = 1) },
                            modifier = Modifier.testTag(item.testTag)
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (val screen = currentScreen) {
                    is AppScreen.Root -> {
                        Scaffold(
                            containerColor = MaterialTheme.colorScheme.background,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            bottomBar = {
                                if (!isWideScreen) {
                                    Column {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                        NavigationBar(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            tonalElevation = 0.dp
                                        ) {
                                            rootNavItems.forEach { item ->
                                                val selected = activeRootTab == item.tab
                                                NavigationBarItem(
                                                    selected = selected,
                                                    onClick = { viewModel.selectRootTab(item.tab) },
                                                    icon = { Icon(if (selected) item.selectedIcon else item.unselectedIcon, item.label) },
                                                    label = { Text(item.label, maxLines = 1) },
                                                    colors = NavigationBarItemDefaults.colors(
                                                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                                        indicatorColor = MaterialTheme.colorScheme.primary,
                                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                    ),
                                                    modifier = Modifier.testTag(item.testTag)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                                when (screen.tab) {
                                    RootTab.HOME -> HomeScreen(
                                        projects = projects,
                                        builds = builds,
                                        downloads = downloads,
                                        githubConnected = gitHubState.isConnected,
                                        githubUsername = prefs.githubUsername,
                                        onNewProject = { showNewProjectDialog = true },
                                        onImportZip = { launchZipImport() },
                                        onOpenAiCoding = { viewModel.navigateTo(AppScreen.AiCodingHub) },
                                        onOpenGitHub = { viewModel.navigateTo(AppScreen.GitHubConnect) },
                                        onOpenBuilder = { viewModel.selectRootTab(RootTab.BUILDER) },
                                        onOpenDownloads = { viewModel.selectRootTab(RootTab.DOWNLOADS) },
                                        onOpenProject = { viewModel.navigateTo(AppScreen.ProjectWorkspace(it)) },
                                        onOpenTermux = { viewModel.navigateTo(AppScreen.TermuxHub(null)) }
                                    )
                                    RootTab.PROJECTS -> ProjectsScreen(
                                        projects = projects,
                                        onNewProject = { showNewProjectDialog = true },
                                        onImportZip = { launchZipImport() },
                                        onOpenGitHub = { viewModel.navigateTo(AppScreen.GitHubConnect) },
                                        onOpenProject = { id, tab -> viewModel.navigateTo(AppScreen.ProjectWorkspace(id, tab)) },
                                        onImportChanges = { launchZipImport(it.id, AiSourceTag.LOCAL_ZIP) },
                                        onOpenDiffReview = { viewModel.navigateTo(AppScreen.DiffReview(it.id)) },
                                        onSaveSnapshot = { snapshotPromptProject = it },
                                        onPullChanges = { viewModel.pullRepoChangesForReview(it) },
                                        onBuildApk = {
                                            viewModel.selectBuilderProject(it)
                                            viewModel.selectRootTab(RootTab.BUILDER)
                                        },
                                        onOpenTesting = { viewModel.navigateTo(AppScreen.TestingWorkspace(it.id)) },
                                        onOpenTermux = { viewModel.navigateTo(AppScreen.TermuxHub(it.id)) },
                                        onDeleteProject = { viewModel.deleteProject(it.id) }
                                    )
                                    RootTab.BUILDER -> BuilderScreen(
                                        projects = projects,
                                        builds = builds,
                                        builderState = builderState,
                                        githubConnected = gitHubState.isConnected,
                                        onSelectProject = { viewModel.selectBuilderProject(it) },
                                        onUpdateConfig = { bt, c, t, m, j, task -> viewModel.updateBuilderConfig(bt, c, t, m, j, task) },
                                        onPushWorkflow = { viewModel.pushWorkflowYamlToGitHub(it) },
                                        onTriggerBuild = { viewModel.triggerRemoteBuild(it) },
                                        onRefreshRuns = { viewModel.refreshWorkflowRuns(it) },
                                        onInspectRun = { p, r -> viewModel.inspectWorkflowRun(p, r) },
                                        onDownloadArtifact = { p, r, a -> viewModel.downloadArtifact(p, r, a) },
                                        onOpenGitHubConnect = { viewModel.navigateTo(AppScreen.GitHubConnect) },
                                        onOpenProjectGit = { viewModel.navigateTo(AppScreen.ProjectWorkspace(it, 3)) }
                                    )
                                    RootTab.DOWNLOADS -> DownloadsScreen(
                                        downloads = downloads,
                                        onInstallAttempt = { apk, err -> viewModel.recordInstallAttempt(apk, err) },
                                        onDeleteApk = { viewModel.deleteApk(it) },
                                        onOpenTesting = { viewModel.navigateTo(AppScreen.TestingWorkspace(it)) },
                                        onShowToast = { viewModel.showToast(it) }
                                    )
                                    RootTab.SETTINGS -> SettingsScreen(
                                        prefs = prefs,
                                        githubConnected = gitHubState.isConnected,
                                        storageBytes = storageBytes,
                                        onOpenGitHubConnect = { viewModel.navigateTo(AppScreen.GitHubConnect) },
                                        onDisconnectGitHub = { viewModel.disconnectGitHub() },
                                        onOpenTermux = { viewModel.navigateTo(AppScreen.TermuxHub(null)) },
                                        onOpenAiCoding = { viewModel.navigateTo(AppScreen.AiCodingHub) },
                                        onSaveSdkDefaults = { c, t, m, j -> viewModel.updateSdkDefaults(c, t, m, j) },
                                        onToggleDarkTheme = { viewModel.setDarkTheme(it) },
                                        onClearCache = { viewModel.clearCache() }
                                    )
                                }
                            }
                        }
                    }

                    is AppScreen.ProjectWorkspace -> {
                        val project = projects.firstOrNull { it.id == screen.projectId }
                        if (project != null) {
                            val snapshots by viewModel.repository.observeSnapshots(project.id).collectAsStateWithLifecycle(emptyList())
                            val pendingChanges by viewModel.repository.observePendingChanges(project.id).collectAsStateWithLifecycle(emptyList())
                            val projectBuilds by viewModel.repository.observeProjectBuilds(project.id).collectAsStateWithLifecycle(emptyList())
                            val projectTests by viewModel.repository.observeProjectTests(project.id).collectAsStateWithLifecycle(emptyList())
                            val files = remember(project.localPath, project.lastModifiedAt) {
                                viewModel.repository.listProjectFiles(File(project.localPath))
                            }
                            ProjectWorkspaceScreen(
                                project = project,
                                initialTab = screen.initialTab,
                                files = files,
                                snapshots = snapshots,
                                pendingChanges = pendingChanges,
                                builds = projectBuilds,
                                tests = projectTests,
                                gitHubState = gitHubState,
                                onBack = { viewModel.navigateBack() },
                                onOpenFile = { rel -> viewModel.navigateTo(AppScreen.FileViewer(project.id, rel)) },
                                onImportZipChanges = { launchZipImport(project.id, AiSourceTag.LOCAL_ZIP) },
                                onImportSingleFile = {
                                    pendingSingleFileProjectId = project.id
                                    singleFilePicker.launch(arrayOf("*/*"))
                                },
                                onOpenDiffReview = { viewModel.navigateTo(AppScreen.DiffReview(project.id)) },
                                onSaveSnapshot = { label -> viewModel.saveSnapshot(project.id, label) },
                                onRestoreSnapshot = { viewModel.restoreSnapshot(project.id, it) },
                                onGenerateWorkflow = { viewModel.ensureWorkflowFileInProject(project) },
                                onBuildApk = {
                                    viewModel.selectBuilderProject(project)
                                    viewModel.selectRootTab(RootTab.BUILDER)
                                },
                                onExportZip = {
                                    pendingExportProjectId = project.id
                                    exportZipLauncher.launch("${project.slug}.zip")
                                },
                                onOpenTermux = { viewModel.navigateTo(AppScreen.TermuxHub(project.id)) },
                                onOpenTesting = { viewModel.navigateTo(AppScreen.TestingWorkspace(project.id)) },
                                onOpenGitHubConnect = { viewModel.navigateTo(AppScreen.GitHubConnect) },
                                onRefreshRepos = { viewModel.refreshGitHubRepos() },
                                onLoadBranches = { o, r -> viewModel.loadBranches(o, r) },
                                onLoadCommits = { o, r, b -> viewModel.loadCommits(o, r, b) },
                                onLinkRepo = { repo, branch -> viewModel.connectRepoToProject(project, repo, branch) },
                                onCreateBranch = { name -> viewModel.createRemoteBranch(project, name) },
                                onPullChanges = { viewModel.pullRepoChangesForReview(project) },
                                onPushFiles = { msg, fileList -> viewModel.pushProjectToGitHub(project, msg, fileList) }
                            )
                        }
                    }

                    is AppScreen.DiffReview -> {
                        val project = projects.firstOrNull { it.id == screen.projectId }
                        if (project != null) {
                            val changes by viewModel.repository.observePendingChanges(project.id).collectAsStateWithLifecycle(emptyList())
                            DiffReviewScreen(
                                project = project,
                                changes = changes,
                                onBack = { viewModel.navigateBack() },
                                onSetResolution = { ch, res -> viewModel.setChangeResolution(ch, res) },
                                onSetAll = { res -> viewModel.setAllResolutions(project.id, res) },
                                onSaveMerge = { ch, merged -> viewModel.saveMergedContent(ch, merged) },
                                onApplySelected = { viewModel.applySelectedChanges(project.id) },
                                onDiscard = { viewModel.discardPendingChanges(project.id) }
                            )
                        }
                    }

                    is AppScreen.FileViewer -> {
                        val project = projects.firstOrNull { it.id == screen.projectId }
                        if (project != null) {
                            val content = remember(project.id, screen.relativePath, project.lastModifiedAt) {
                                viewModel.readFileText(project, screen.relativePath)
                            }
                            FileViewerScreen(
                                project = project,
                                relativePath = screen.relativePath,
                                initialContent = content,
                                onBack = { viewModel.navigateBack() },
                                onSave = { updated -> viewModel.saveFileContent(project.id, screen.relativePath, updated) }
                            )
                        }
                    }

                    is AppScreen.AiCodingHub -> AiCodingHubScreen(
                        projects = projects,
                        onBack = { viewModel.navigateBack() },
                        onImportZipAsNew = { src -> launchZipImport(null, src) },
                        onImportDiffIntoProject = { pid, src -> launchZipImport(pid, src) }
                    )

                    is AppScreen.GitHubConnect -> GitHubConnectScreen(
                        prefs = prefs,
                        state = gitHubState,
                        onBack = { viewModel.navigateBack() },
                        onConnectToken = { viewModel.connectGitHubWithToken(it) },
                        onStartDeviceFlow = { viewModel.startGitHubDeviceFlow(it) },
                        onDisconnect = { viewModel.disconnectGitHub() },
                        onRefreshRepos = { viewModel.refreshGitHubRepos() },
                        onCloneRepo = { repo, branch -> viewModel.cloneRepoAsNewProject(repo, branch) }
                    )

                    is AppScreen.TermuxHub -> {
                        val project = screen.projectId?.let { id -> projects.firstOrNull { it.id == id } }
                        TermuxHubScreen(
                            project = project,
                            onBack = { viewModel.navigateBack() },
                            onExportZip = {
                                if (project != null) {
                                    pendingExportProjectId = project.id
                                    exportZipLauncher.launch("${project.slug}.zip")
                                }
                            },
                            onShowToast = { viewModel.showToast(it) }
                        )
                    }

                    is AppScreen.TestingWorkspace -> {
                        val project = projects.firstOrNull { it.id == screen.projectId }
                        if (project != null) {
                            val tests by viewModel.repository.observeProjectTests(project.id).collectAsStateWithLifecycle(emptyList())
                            val projApks = remember(downloads, project.id) { downloads.filter { it.projectId == project.id } }
                            TestingWorkspaceScreen(
                                project = project,
                                tests = tests,
                                downloads = projApks,
                                onBack = { viewModel.navigateBack() },
                                onSaveTest = { viewModel.saveTestRecord(it) },
                                onDeleteTest = { viewModel.deleteTestRecord(it) },
                                onOpenAiHub = { viewModel.navigateTo(AppScreen.AiCodingHub) },
                                onShowToast = { viewModel.showToast(it) }
                            )
                        }
                    }
                }

                // Snackbar host on secondary screens too
                if (!isRootScreen) {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(bottom = 16.dp)
                    )
                }

                // Busy progress scrim
                if (isBusy) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    // Dialogs
    if (showNewProjectDialog) {
        NewProjectDialog(
            defaultCompileSdk = prefs.defaultCompileSdk,
            defaultTargetSdk = prefs.defaultTargetSdk,
            defaultMinSdk = prefs.defaultMinSdk,
            onDismiss = { showNewProjectDialog = false },
            onCreate = { name, type, pkg, c, t, m ->
                viewModel.createProject(name, type, pkg, c, t, m, AiSourceTag.MANUAL)
                showNewProjectDialog = false
            }
        )
    }

    snapshotPromptProject?.let { proj ->
        AlertDialog(
            onDismissRequest = { snapshotPromptProject = null },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Save Snapshot · ${proj.name}") },
            text = {
                OutlinedTextField(
                    value = snapshotPromptLabel,
                    onValueChange = { snapshotPromptLabel = it },
                    label = { Text("Snapshot label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveSnapshot(proj.id, snapshotPromptLabel.ifBlank { "Manual snapshot" })
                        snapshotPromptLabel = ""
                        snapshotPromptProject = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { snapshotPromptProject = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingSingleFileUri?.let { uri ->
        val pid = pendingSingleFileProjectId
        AlertDialog(
            onDismissRequest = {
                pendingSingleFileUri = null
                pendingSingleFileProjectId = null
            },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Target Project Path") },
            text = {
                OutlinedTextField(
                    value = singleFileTargetPath,
                    onValueChange = { singleFileTargetPath = it },
                    label = { Text("Relative path inside project") },
                    placeholder = { Text("app/src/main/java/MainActivity.kt") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pid != null) {
                            viewModel.importSingleFileForDiff(pid, uri, singleFileTargetPath, AiSourceTag.LOCAL_ZIP)
                        }
                        pendingSingleFileUri = null
                        pendingSingleFileProjectId = null
                    },
                    enabled = singleFileTargetPath.isNotBlank() && !singleFileTargetPath.endsWith("/"),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Stage & Diff") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingSingleFileUri = null
                        pendingSingleFileProjectId = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cancel") }
            }
        )
    }
}
