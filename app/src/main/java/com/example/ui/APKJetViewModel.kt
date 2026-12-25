package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.APKJetApplication
import com.example.androidbridge.ApkBridge
import com.example.data.*
import com.example.engine.FileDiffEngine
import com.example.engine.WorkflowAdapterGenerator
import com.example.github.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class RootTab(val label: String) {
    HOME("Home"),
    PROJECTS("Projects"),
    BUILDER("Builder"),
    DOWNLOADS("Downloads"),
    SETTINGS("Settings")
}

sealed class AppScreen {
    data class Root(val tab: RootTab) : AppScreen()
    data class ProjectWorkspace(val projectId: String, val initialTab: Int = 0) : AppScreen()
    data class DiffReview(val projectId: String) : AppScreen()
    data class FileViewer(val projectId: String, val relativePath: String) : AppScreen()
    data object AiCodingHub : AppScreen()
    data class TermuxHub(val projectId: String? = null) : AppScreen()
    data object GitHubConnect : AppScreen()
    data class TestingWorkspace(val projectId: String) : AppScreen()
}

data class BuilderUiState(
    val selectedProjectId: String? = null,
    val buildType: BuildType = BuildType.DEBUG_APK,
    val compileSdk: Int = 36,
    val targetSdk: Int = 36,
    val minSdk: Int = 24,
    val javaVersion: String = "17",
    val gradleTask: String = "assembleDebug",
    val isDispatching: Boolean = false,
    val isPolling: Boolean = false,
    val activeRuns: List<GhWorkflowRun> = emptyList(),
    val selectedRun: GhWorkflowRun? = null,
    val selectedRunJobs: List<GhWorkflowJob> = emptyList(),
    val selectedRunLogs: String = "",
    val selectedRunArtifacts: List<GhArtifact> = emptyList(),
    val isLoadingDetails: Boolean = false,
    val downloadingArtifactId: Long? = null,
    val lastError: String? = null
)

data class GitHubUiState(
    val isConnected: Boolean = false,
    val isLoading: Boolean = false,
    val repos: List<GhRepo> = emptyList(),
    val branches: List<GhBranch> = emptyList(),
    val commits: List<GhCommit> = emptyList(),
    val deviceCode: GhDeviceCode? = null,
    val deviceFlowActive: Boolean = false,
    val error: String? = null
)

class APKJetViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as APKJetApplication
    val repository = app.repository
    val preferencesStore = app.preferencesStore
    val credentialStore = app.credentialStore
    private val github = app.gitHubClient

    private val _backStack = MutableStateFlow<List<AppScreen>>(listOf(AppScreen.Root(RootTab.HOME)))
    val currentScreen: StateFlow<AppScreen> = _backStack.map { it.last() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppScreen.Root(RootTab.HOME))

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _storageBytes = MutableStateFlow(0L)
    val storageBytes: StateFlow<Long> = _storageBytes.asStateFlow()

    private val _builderState = MutableStateFlow(BuilderUiState())
    val builderState: StateFlow<BuilderUiState> = _builderState.asStateFlow()

    private val _gitHubState = MutableStateFlow(GitHubUiState(isConnected = credentialStore.hasGithubToken()))
    val gitHubState: StateFlow<GitHubUiState> = _gitHubState.asStateFlow()

    val prefs: StateFlow<AppPreferences> = preferencesStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val projects: StateFlow<List<ProjectEntity>> = repository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val builds: StateFlow<List<BuildRecordEntity>> = repository.allBuilds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<ApkDownloadEntity>> = repository.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTests: StateFlow<List<TestRecordEntity>> = repository.allTests
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var devicePollJob: Job? = null
    private var runPollJob: Job? = null

    init {
        refreshStorageUsage()
        if (credentialStore.hasGithubToken()) {
            refreshGitHubRepos()
        }
    }

    // --- Navigation ---
    fun selectRootTab(tab: RootTab) {
        _backStack.value = listOf(AppScreen.Root(tab))
        if (tab == RootTab.BUILDER && _builderState.value.selectedProjectId == null) {
            projects.value.firstOrNull()?.let { selectBuilderProject(it) }
        }
    }

    fun navigateTo(screen: AppScreen) {
        val stack = _backStack.value
        if (stack.lastOrNull() != screen) {
            _backStack.value = stack + screen
        }
    }

    fun navigateBack(): Boolean {
        val stack = _backStack.value
        return if (stack.size > 1) {
            _backStack.value = stack.dropLast(1)
            true
        } else false
    }

    fun clearToast() { _toastMessage.value = null }
    fun showToast(msg: String) { _toastMessage.value = msg }

    fun refreshStorageUsage() {
        viewModelScope.launch { _storageBytes.value = repository.getLocalStorageUsageBytes() }
    }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearStagingAndExports()
            refreshStorageUsage()
            showToast("Cleared temporary staging & export files")
        }
    }

    fun onAppResumed() {
        viewModelScope.launch { repository.refreshApkInstallStatuses() }
    }

    // --- Project Creation & ZIP / File Import ---
    fun createProject(
        name: String,
        type: ProjectType,
        packageName: String,
        compileSdk: Int,
        targetSdk: Int,
        minSdk: Int,
        aiSource: AiSourceTag,
        openAfter: Boolean = true
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                repository.createBlankProject(name, type, packageName, compileSdk, targetSdk, minSdk, aiSource)
            }.onSuccess { project ->
                refreshStorageUsage()
                showToast("Created ${project.name}")
                if (openAfter) navigateTo(AppScreen.ProjectWorkspace(project.id))
            }.onFailure { showToast("Create failed: ${it.message}") }
            _isBusy.value = false
        }
    }

    fun importZipAsNewProject(uri: Uri, nameOverride: String?, aiSource: AiSourceTag) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                repository.importZipAsNewProject(uri, nameOverride, aiSource)
            }.onSuccess { project ->
                refreshStorageUsage()
                showToast("Imported ${project.name} (${project.fileCount} files)")
                navigateTo(AppScreen.ProjectWorkspace(project.id))
            }.onFailure { showToast("ZIP import failed: ${it.message}") }
            _isBusy.value = false
        }
    }

    fun importZipChangesForDiff(projectId: String, uri: Uri, aiSource: AiSourceTag) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                repository.stageZipForDiff(projectId, uri, aiSource)
            }.onSuccess { count ->
                refreshStorageUsage()
                showToast("Found $count changed file(s) ready for review")
                navigateTo(AppScreen.DiffReview(projectId))
            }.onFailure { showToast("Compare failed: ${it.message}") }
            _isBusy.value = false
        }
    }

    fun importSingleFileForDiff(projectId: String, uri: Uri, targetRelPath: String, aiSource: AiSourceTag) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                repository.stageSingleFileForDiff(projectId, uri, targetRelPath, aiSource)
            }.onSuccess { count ->
                showToast("Staged $targetRelPath ($count change)")
                navigateTo(AppScreen.DiffReview(projectId))
            }.onFailure { showToast("File import failed: ${it.message}") }
            _isBusy.value = false
        }
    }

    fun setChangeResolution(change: PendingChangeEntity, resolution: DiffResolution) {
        viewModelScope.launch { repository.updateChangeResolution(change, resolution) }
    }

    fun setAllResolutions(projectId: String, resolution: DiffResolution) {
        viewModelScope.launch { repository.setAllChangeResolutions(projectId, resolution) }
    }

    fun saveMergedContent(change: PendingChangeEntity, mergedText: String) {
        viewModelScope.launch {
            runCatching { repository.saveMergedFileContent(change, mergedText) }
                .onSuccess { showToast("Saved manual merge for ${change.relativePath}") }
                .onFailure { showToast("Merge save failed: ${it.message}") }
        }
    }

    fun applySelectedChanges(projectId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { repository.applySelectedChanges(projectId) }
                .onSuccess { (count, _) ->
                    refreshStorageUsage()
                    showToast("Applied $count file(s). Recovery snapshot saved.")
                    navigateBack()
                }
                .onFailure { showToast(it.message ?: "Apply failed") }
            _isBusy.value = false
        }
    }

    fun discardPendingChanges(projectId: String) {
        viewModelScope.launch {
            repository.clearPendingChanges(projectId)
            showToast("Discarded staged import changes")
            navigateBack()
        }
    }

    fun saveSnapshot(projectId: String, label: String) {
        viewModelScope.launch {
            runCatching { repository.saveSnapshot(projectId, label) }
                .onSuccess {
                    refreshStorageUsage()
                    showToast("Snapshot saved: ${it.label}")
                }
                .onFailure { showToast("Snapshot failed: ${it.message}") }
        }
    }

    fun restoreSnapshot(projectId: String, snapshot: SnapshotEntity) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { repository.restoreSnapshot(projectId, snapshot) }
                .onSuccess { showToast("Restored '${snapshot.label}' (safety backup saved)") }
                .onFailure { showToast("Restore failed: ${it.message}") }
            _isBusy.value = false
        }
    }

    fun saveFileContent(projectId: String, relativePath: String, content: String) {
        viewModelScope.launch {
            runCatching { repository.writeProjectFile(projectId, relativePath, content) }
                .onSuccess { showToast("Saved $relativePath") }
                .onFailure { showToast("Save failed: ${it.message}") }
        }
    }

    fun ensureWorkflowFileInProject(project: ProjectEntity) {
        viewModelScope.launch {
            val type = runCatching { ProjectType.valueOf(project.projectType) }.getOrDefault(ProjectType.ANDROID_KOTLIN)
            val yaml = WorkflowAdapterGenerator.generateWorkflowYaml(
                projectType = type,
                compileSdk = project.compileSdk,
                javaVersion = prefs.value.defaultJavaVersion
            )
            runCatching {
                repository.writeProjectFile(project.id, WorkflowAdapterGenerator.WORKFLOW_PATH, yaml)
            }.onSuccess {
                showToast("Generated ${WorkflowAdapterGenerator.WORKFLOW_PATH}")
            }.onFailure { showToast("Workflow generation failed: ${it.message}") }
        }
    }

    fun exportProjectZip(projectId: String, destUri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                val out = app.contentResolver.openOutputStream(destUri)
                    ?: error("Could not open export destination")
                out.use { repository.exportProjectZip(projectId, it) }
            }.onSuccess { bytes ->
                showToast("Exported ZIP (${ApkBridge.formatBytes(bytes)})")
            }.onFailure { showToast("Export failed: ${it.message}") }
            _isBusy.value = false
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            refreshStorageUsage()
            showToast("Project deleted")
            selectRootTab(RootTab.PROJECTS)
        }
    }

    // --- GitHub Auth (PAT & RFC 8628 Device Flow OAuth) ---
    fun connectGitHubWithToken(token: String) {
        val clean = token.trim()
        if (clean.isBlank()) {
            _gitHubState.update { it.copy(error = "Enter a valid GitHub token.") }
            return
        }
        viewModelScope.launch {
            _gitHubState.update { it.copy(isLoading = true, error = null) }
            when (val res = github.getAuthenticatedUser(clean)) {
                is GitHubResult.Success -> {
                    credentialStore.saveGithubToken(clean)
                    preferencesStore.setGithubProfile(res.data.login, res.data.avatarUrl, res.data.scopes)
                    _gitHubState.update { it.copy(isConnected = true, isLoading = false, error = null) }
                    showToast("Connected to GitHub as @${res.data.login}")
                    refreshGitHubRepos()
                }
                is GitHubResult.Error -> {
                    _gitHubState.update { it.copy(isLoading = false, error = res.message) }
                }
            }
        }
    }

    fun startGitHubDeviceFlow(clientId: String) {
        val cleanId = clientId.trim()
        if (cleanId.isBlank()) {
            _gitHubState.update { it.copy(error = "Enter your GitHub OAuth App Client ID.") }
            return
        }
        viewModelScope.launch {
            preferencesStore.setOAuthClientId(cleanId)
            _gitHubState.update { it.copy(isLoading = true, error = null) }
            when (val res = github.startDeviceFlow(cleanId)) {
                is GitHubResult.Success -> {
                    val dc = res.data
                    _gitHubState.update { it.copy(isLoading = false, deviceCode = dc, deviceFlowActive = true) }
                    pollDeviceFlow(cleanId, dc)
                }
                is GitHubResult.Error -> {
                    _gitHubState.update { it.copy(isLoading = false, error = res.message) }
                }
            }
        }
    }

    private fun pollDeviceFlow(clientId: String, dc: GhDeviceCode) {
        devicePollJob?.cancel()
        devicePollJob = viewModelScope.launch {
            val intervalMs = (dc.interval.coerceAtLeast(5)) * 1000L
            repeat(60) {
                delay(intervalMs)
                when (val poll = github.pollDeviceToken(clientId, dc.deviceCode)) {
                    is GitHubResult.Success -> {
                        val token = poll.data
                        if (!token.isNullOrBlank()) {
                            _gitHubState.update { it.copy(deviceFlowActive = false, deviceCode = null) }
                            connectGitHubWithToken(token)
                            return@launch
                        }
                    }
                    is GitHubResult.Error -> {
                        _gitHubState.update { it.copy(deviceFlowActive = false, deviceCode = null, error = poll.message) }
                        return@launch
                    }
                }
            }
            _gitHubState.update { it.copy(deviceFlowActive = false, deviceCode = null, error = "OAuth code expired.") }
        }
    }

    fun disconnectGitHub() {
        devicePollJob?.cancel()
        credentialStore.clearGithubToken()
        viewModelScope.launch {
            preferencesStore.clearGithubProfile()
            _gitHubState.value = GitHubUiState(isConnected = false)
            showToast("Disconnected GitHub & cleared encrypted token")
        }
    }

    fun refreshGitHubRepos() {
        if (!credentialStore.hasGithubToken()) return
        viewModelScope.launch {
            _gitHubState.update { it.copy(isLoading = true, error = null) }
            when (val res = github.listRepos()) {
                is GitHubResult.Success -> _gitHubState.update { it.copy(isConnected = true, isLoading = false, repos = res.data) }
                is GitHubResult.Error -> _gitHubState.update { it.copy(isLoading = false, error = res.message) }
            }
        }
    }

    fun loadBranches(owner: String, repo: String) {
        viewModelScope.launch {
            when (val res = github.listBranches(owner, repo)) {
                is GitHubResult.Success -> _gitHubState.update { it.copy(branches = res.data, error = null) }
                is GitHubResult.Error -> showToast(res.message)
            }
        }
    }

    fun loadCommits(owner: String, repo: String, branch: String) {
        viewModelScope.launch {
            when (val res = github.listCommits(owner, repo, branch)) {
                is GitHubResult.Success -> _gitHubState.update { it.copy(commits = res.data) }
                is GitHubResult.Error -> showToast(res.message)
            }
        }
    }

    fun createRemoteBranch(project: ProjectEntity, newBranch: String) {
        val currentSha = _gitHubState.value.branches.firstOrNull { it.name == project.githubBranch }?.sha
            ?: project.lastSyncedSha.takeIf { it.isNotBlank() }
        if (currentSha == null) {
            showToast("Load branches first to determine base SHA.")
            return
        }
        viewModelScope.launch {
            when (val res = github.createBranch(project.githubOwner, project.githubRepo, newBranch.trim(), currentSha)) {
                is GitHubResult.Success -> {
                    repository.updateProject(project.copy(githubBranch = res.data.name, lastSyncedSha = res.data.sha))
                    loadBranches(project.githubOwner, project.githubRepo)
                    showToast("Created branch '${res.data.name}'")
                }
                is GitHubResult.Error -> showToast(res.message)
            }
        }
    }

    fun connectRepoToProject(project: ProjectEntity, repo: GhRepo, branch: String) {
        viewModelScope.launch {
            repository.updateProject(
                project.copy(
                    githubOwner = repo.owner,
                    githubRepo = repo.name,
                    githubBranch = branch.ifBlank { repo.defaultBranch },
                    lastModifiedAt = System.currentTimeMillis()
                )
            )
            showToast("Linked ${repo.fullName} ($branch)")
            loadBranches(repo.owner, repo.name)
            loadCommits(repo.owner, repo.name, branch.ifBlank { repo.defaultBranch })
        }
    }

    fun cloneRepoAsNewProject(repo: GhRepo, branch: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val tmpZip = File(app.cacheDir, "clone_${repo.name}.zip")
            val targetBranch = branch.ifBlank { repo.defaultBranch }
            val dl = github.downloadZipball(repo.owner, repo.name, targetBranch) { stream, _ ->
                stream.use { inp -> tmpZip.outputStream().use { out -> inp.copyTo(out) } }
            }
            when (dl) {
                is GitHubResult.Success -> {
                    runCatching {
                        val sha = when (val b = github.listBranches(repo.owner, repo.name)) {
                            is GitHubResult.Success -> b.data.firstOrNull { it.name == targetBranch }?.sha.orEmpty()
                            else -> ""
                        }
                        repository.importZipFromFileAsNewProject(tmpZip, repo.name, repo.owner, repo.name, targetBranch, sha)
                    }.onSuccess { proj ->
                        tmpZip.delete()
                        refreshStorageUsage()
                        showToast("Cloned ${repo.fullName}")
                        navigateTo(AppScreen.ProjectWorkspace(proj.id))
                    }.onFailure {
                        tmpZip.delete()
                        showToast("Clone extract failed: ${it.message}")
                    }
                }
                is GitHubResult.Error -> {
                    tmpZip.delete()
                    showToast(dl.message)
                }
            }
            _isBusy.value = false
        }
    }

    fun pullRepoChangesForReview(project: ProjectEntity) {
        if (project.githubOwner.isBlank() || project.githubRepo.isBlank()) {
            showToast("Connect a GitHub repository first.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val tmpDir = File(repository.stagingRoot, "${project.id}_pull")
            val dl = github.downloadZipball(project.githubOwner, project.githubRepo, project.githubBranch) { stream, _ ->
                com.example.engine.ZipSecurityExtractor.extractSafely(stream, tmpDir, stripCommonRoot = true)
            }
            when (dl) {
                is GitHubResult.Success -> {
                    runCatching {
                        repository.stageDirectoryForDiff(project.id, tmpDir, "GitHub Pull (${project.githubBranch})")
                    }.onSuccess { count ->
                        showToast("Pull compared: $count changed file(s)")
                        navigateTo(AppScreen.DiffReview(project.id))
                    }.onFailure { showToast("Pull diff failed: ${it.message}") }
                }
                is GitHubResult.Error -> showToast(dl.message)
            }
            _isBusy.value = false
        }
    }

    fun pushProjectToGitHub(project: ProjectEntity, commitMessage: String, files: List<String>) {
        if (project.githubOwner.isBlank() || project.githubRepo.isBlank()) {
            showToast("Connect a GitHub repository first.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val root = File(project.localPath)
            val pairs = files.mapNotNull { rel ->
                val f = File(root, rel)
                if (f.exists() && f.isFile) rel to f else null
            }
            when (val res = github.commitAndPush(
                owner = project.githubOwner,
                repo = project.githubRepo,
                branch = project.githubBranch,
                expectedParentSha = project.lastSyncedSha.takeIf { it.isNotBlank() },
                message = commitMessage.ifBlank { "Update from APKJet" },
                filesToUpsert = pairs,
                pathsToDelete = emptyList()
            )) {
                is GitHubResult.Success -> {
                    repository.updateProject(
                        project.copy(
                            lastSyncedSha = res.data.commitSha,
                            lastModifiedAt = System.currentTimeMillis()
                        )
                    )
                    showToast("Pushed ${res.data.filesUpdated} file(s) -> ${res.data.commitSha.take(7)}")
                    loadCommits(project.githubOwner, project.githubRepo, project.githubBranch)
                }
                is GitHubResult.Error -> showToast(res.message)
            }
            _isBusy.value = false
        }
    }

    fun pushWorkflowYamlToGitHub(project: ProjectEntity) {
        if (project.githubOwner.isBlank() || project.githubRepo.isBlank()) {
            showToast("Connect a GitHub repository first.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val type = runCatching { ProjectType.valueOf(project.projectType) }.getOrDefault(ProjectType.ANDROID_KOTLIN)
            val yaml = WorkflowAdapterGenerator.generateWorkflowYaml(
                projectType = type,
                compileSdk = _builderState.value.compileSdk,
                javaVersion = _builderState.value.javaVersion,
                defaultBuildType = _builderState.value.buildType,
                customGradleTask = _builderState.value.gradleTask
            )
            // Save locally first
            repository.writeProjectFile(project.id, WorkflowAdapterGenerator.WORKFLOW_PATH, yaml)
            when (val res = github.putSingleFile(
                owner = project.githubOwner,
                repo = project.githubRepo,
                branch = project.githubBranch,
                repoPath = WorkflowAdapterGenerator.WORKFLOW_PATH,
                content = yaml,
                message = "ci: add APKJet SDK ${_builderState.value.compileSdk} build workflow"
            )) {
                is GitHubResult.Success -> {
                    repository.updateProject(project.copy(hasWorkflowFile = true, lastSyncedSha = res.data))
                    showToast("Pushed apkjet-build.yml to ${project.githubOwner}/${project.githubRepo}")
                }
                is GitHubResult.Error -> showToast(res.message)
            }
            _isBusy.value = false
        }
    }

    // --- Remote APK Builder (GitHub Actions) ---
    fun selectBuilderProject(project: ProjectEntity) {
        _builderState.update {
            it.copy(
                selectedProjectId = project.id,
                compileSdk = project.compileSdk,
                targetSdk = project.targetSdk,
                minSdk = project.minSdk,
                lastError = null
            )
        }
        if (project.githubOwner.isNotBlank() && project.githubRepo.isNotBlank() && credentialStore.hasGithubToken()) {
            refreshWorkflowRuns(project)
        }
    }

    fun updateBuilderConfig(
        buildType: BuildType? = null,
        compileSdk: Int? = null,
        targetSdk: Int? = null,
        minSdk: Int? = null,
        javaVersion: String? = null,
        gradleTask: String? = null
    ) {
        _builderState.update { cur ->
            val nextType = buildType ?: cur.buildType
            val nextTask = gradleTask ?: if (buildType != null) nextType.defaultGradleTask else cur.gradleTask
            cur.copy(
                buildType = nextType,
                compileSdk = compileSdk ?: cur.compileSdk,
                targetSdk = targetSdk ?: cur.targetSdk,
                minSdk = minSdk ?: cur.minSdk,
                javaVersion = javaVersion ?: cur.javaVersion,
                gradleTask = nextTask
            )
        }
    }

    fun triggerRemoteBuild(project: ProjectEntity) {
        if (!credentialStore.hasGithubToken()) {
            showToast("Connect GitHub in Settings first.")
            navigateTo(AppScreen.GitHubConnect)
            return
        }
        if (project.githubOwner.isBlank() || project.githubRepo.isBlank()) {
            showToast("Link a GitHub repository to this project first.")
            return
        }
        viewModelScope.launch {
            val st = _builderState.value
            _builderState.update { it.copy(isDispatching = true, lastError = null) }

            val wfFile = when (val wfs = github.listWorkflows(project.githubOwner, project.githubRepo)) {
                is GitHubResult.Success -> wfs.data.firstOrNull {
                    it.path.contains("apkjet-build") || it.name.contains("APKJet", true)
                }?.path?.substringAfterLast('/') ?: wfs.data.firstOrNull()?.path?.substringAfterLast('/')
                is GitHubResult.Error -> {
                    _builderState.update { it.copy(isDispatching = false, lastError = wfs.message) }
                    return@launch
                }
            }

            if (wfFile == null) {
                _builderState.update {
                    it.copy(
                        isDispatching = false,
                        lastError = "No GitHub Actions workflow found. Tap 'Push SDK 36 Workflow' first."
                    )
                }
                return@launch
            }

            val inputType = when (st.buildType) {
                BuildType.DEBUG_APK -> "debug"
                BuildType.RELEASE_APK -> "release"
                BuildType.AAB -> "aab"
            }
            val inputs = mapOf(
                "build_type" to inputType,
                "gradle_task" to st.gradleTask,
                "compile_sdk" to st.compileSdk.toString()
            )
            when (val disp = github.triggerWorkflowDispatch(
                owner = project.githubOwner,
                repo = project.githubRepo,
                workflowIdOrFile = wfFile,
                ref = project.githubBranch,
                inputs = inputs
            )) {
                is GitHubResult.Success -> {
                    val recordId = UUID.randomUUID().toString()
                    repository.saveBuildRecord(
                        BuildRecordEntity(
                            id = recordId,
                            projectId = project.id,
                            projectName = project.name,
                            repository = "${project.githubOwner}/${project.githubRepo}",
                            branch = project.githubBranch,
                            commitSha = project.lastSyncedSha.ifBlank { "HEAD" },
                            buildType = st.buildType.name,
                            gradleTask = st.gradleTask,
                            sdkVersion = st.compileSdk,
                            status = BuildStatus.QUEUED.name
                        )
                    )
                    repository.updateProject(project.copy(lastBuildStatus = BuildStatus.QUEUED.name, lastBuildId = recordId))
                    _builderState.update { it.copy(isDispatching = false) }
                    showToast("Triggered GitHub Actions workflow on ${project.githubBranch}")
                    delay(2500)
                    refreshWorkflowRuns(project, autoPoll = true)
                }
                is GitHubResult.Error -> {
                    _builderState.update { it.copy(isDispatching = false, lastError = disp.message) }
                    showToast(disp.message)
                }
            }
        }
    }

    fun refreshWorkflowRuns(project: ProjectEntity, autoPoll: Boolean = false) {
        if (project.githubOwner.isBlank() || project.githubRepo.isBlank() || !credentialStore.hasGithubToken()) return
        runPollJob?.cancel()
        runPollJob = viewModelScope.launch {
            _builderState.update { it.copy(isPolling = true) }
            do {
                when (val res = github.listWorkflowRuns(project.githubOwner, project.githubRepo, 15)) {
                    is GitHubResult.Success -> {
                        val runs = res.data
                        _builderState.update { it.copy(activeRuns = runs, lastError = null) }
                        val latest = runs.firstOrNull()
                        if (latest != null) {
                            val mappedStatus = mapRunStatus(latest)
                            repository.saveBuildRecord(
                                BuildRecordEntity(
                                    id = "run_${latest.id}",
                                    projectId = project.id,
                                    projectName = project.name,
                                    repository = "${project.githubOwner}/${project.githubRepo}",
                                    branch = latest.headBranch,
                                    commitSha = latest.headSha.take(7),
                                    buildType = _builderState.value.buildType.name,
                                    gradleTask = _builderState.value.gradleTask,
                                    sdkVersion = _builderState.value.compileSdk,
                                    workflowRunId = latest.id,
                                    workflowName = latest.name,
                                    status = mappedStatus.name,
                                    htmlRunUrl = latest.htmlUrl
                                )
                            )
                            repository.updateProject(
                                project.copy(lastBuildStatus = mappedStatus.name, lastBuildId = "run_${latest.id}")
                            )
                        }
                        val stillRunning = runs.any { it.status == "queued" || it.status == "in_progress" }
                        if (!autoPoll || !stillRunning) break
                    }
                    is GitHubResult.Error -> {
                        _builderState.update { it.copy(lastError = res.message) }
                        break
                    }
                }
                delay(8000)
            } while (autoPoll)
            _builderState.update { it.copy(isPolling = false) }
        }
    }

    fun inspectWorkflowRun(project: ProjectEntity, run: GhWorkflowRun) {
        viewModelScope.launch {
            _builderState.update {
                it.copy(
                    selectedRun = run,
                    isLoadingDetails = true,
                    selectedRunJobs = emptyList(),
                    selectedRunLogs = "",
                    selectedRunArtifacts = emptyList()
                )
            }
            val jobs = when (val r = github.getRunJobs(project.githubOwner, project.githubRepo, run.id)) {
                is GitHubResult.Success -> r.data
                is GitHubResult.Error -> emptyList()
            }
            val artifacts = when (val r = github.listRunArtifacts(project.githubOwner, project.githubRepo, run.id)) {
                is GitHubResult.Success -> r.data
                is GitHubResult.Error -> emptyList()
            }
            val logs = if (run.status == "completed") {
                when (val r = github.downloadRunLogsText(project.githubOwner, project.githubRepo, run.id)) {
                    is GitHubResult.Success -> r.data
                    is GitHubResult.Error -> "Could not load logs: ${r.message}"
                }
            } else "Build is still running (${run.status}). Refresh once completed to view full logs."

            _builderState.update {
                it.copy(
                    isLoadingDetails = false,
                    selectedRunJobs = jobs,
                    selectedRunArtifacts = artifacts,
                    selectedRunLogs = logs
                )
            }
        }
    }

    fun downloadArtifact(project: ProjectEntity, run: GhWorkflowRun, artifact: GhArtifact) {
        viewModelScope.launch {
            _builderState.update { it.copy(downloadingArtifactId = artifact.id) }
            when (val res = github.downloadAndExtractArtifact(
                owner = project.githubOwner,
                repo = project.githubRepo,
                artifactId = artifact.id,
                destinationDir = repository.apksRoot
            )) {
                is GitHubResult.Success -> {
                    res.data.forEach { file ->
                        val type = if (file.name.endsWith(".aab", true)) BuildType.AAB.displayName else _builderState.value.buildType.displayName
                        repository.registerDownloadedApk(
                            projectId = project.id,
                            buildRecordId = "run_${run.id}",
                            projectName = project.name,
                            file = file,
                            buildType = type
                        )
                    }
                    refreshStorageUsage()
                    showToast("Downloaded ${res.data.size} artifact file(s) to Downloads")
                }
                is GitHubResult.Error -> showToast(res.message)
            }
            _builderState.update { it.copy(downloadingArtifactId = null) }
        }
    }

    fun deleteApk(apk: ApkDownloadEntity) {
        viewModelScope.launch {
            repository.deleteApkDownload(apk)
            refreshStorageUsage()
            showToast("Deleted ${apk.fileName}")
        }
    }

    fun recordInstallAttempt(apk: ApkDownloadEntity, error: String = "") {
        viewModelScope.launch { repository.markApkInstallRequested(apk, error) }
    }

    // --- Testing & Bug Reports ---
    fun saveTestRecord(record: TestRecordEntity) {
        viewModelScope.launch {
            repository.saveTestRecord(record.copy(updatedAt = System.currentTimeMillis()))
            showToast("Saved test report (${record.status})")
        }
    }

    fun deleteTestRecord(id: String) {
        viewModelScope.launch { repository.deleteTestRecord(id) }
    }

    // --- Preferences ---
    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDarkTheme(enabled) }
    }

    fun updateSdkDefaults(compileSdk: Int, targetSdk: Int, minSdk: Int, javaVersion: String) {
        viewModelScope.launch {
            preferencesStore.updateSdkDefaults(compileSdk, targetSdk, minSdk, javaVersion)
            _builderState.update { it.copy(compileSdk = compileSdk, targetSdk = targetSdk, minSdk = minSdk, javaVersion = javaVersion) }
            showToast("Updated SDK defaults")
        }
    }

    fun readFileText(project: ProjectEntity, relativePath: String): String =
        FileDiffEngine.readTextSafe(File(project.localPath, relativePath))

    private fun mapRunStatus(run: GhWorkflowRun): BuildStatus = when (run.status) {
        "queued", "waiting", "pending" -> BuildStatus.QUEUED
        "in_progress" -> BuildStatus.IN_PROGRESS
        "completed" -> when (run.conclusion) {
            "success" -> BuildStatus.SUCCESS
            "cancelled" -> BuildStatus.CANCELLED
            else -> BuildStatus.FAILURE
        }
        else -> BuildStatus.IDLE
    }
}
