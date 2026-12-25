package com.example.github

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Real HTTPS client for GitHub REST API v2022-11-28 and RFC 8628 OAuth Device Flow.
 * Never logs or hardcodes Authorization tokens.
 */
class GitHubApiClient(
    private val tokenProvider: () -> String?
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val apiBase = "https://api.github.com"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun authedRequest(url: String, tokenOverride: String? = null): Request.Builder {
        val token = tokenOverride ?: tokenProvider().orEmpty()
        return Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "APKJet-Android/1.0")
            .apply {
                if (token.isNotBlank()) {
                    header("Authorization", "Bearer $token")
                }
            }
    }

    // --- OAuth Device Flow (RFC 8628) ---
    suspend fun startDeviceFlow(clientId: String): GitHubResult<GhDeviceCode> =
        withContext(Dispatchers.IO) {
            runCatching {
                val form = FormBody.Builder()
                    .add("client_id", clientId.trim())
                    .add("scope", "repo workflow read:user")
                    .build()
                val req = Request.Builder()
                    .url("https://github.com/login/device/code")
                    .header("Accept", "application/json")
                    .post(form)
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext GitHubResult.Error("Device flow failed (${resp.code}): check OAuth Client ID", resp.code)
                    }
                    val obj = JSONObject(body)
                    if (obj.has("error")) {
                        return@withContext GitHubResult.Error(obj.optString("error_description", obj.getString("error")))
                    }
                    GitHubResult.Success(
                        GhDeviceCode(
                            deviceCode = obj.getString("device_code"),
                            userCode = obj.getString("user_code"),
                            verificationUri = obj.getString("verification_uri"),
                            expiresIn = obj.optInt("expires_in", 900),
                            interval = obj.optInt("interval", 5)
                        )
                    )
                }
            }.getOrElse { GitHubResult.Error(it.message ?: "Network error starting GitHub OAuth") }
        }

    suspend fun pollDeviceToken(clientId: String, deviceCode: String): GitHubResult<String?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val form = FormBody.Builder()
                    .add("client_id", clientId.trim())
                    .add("device_code", deviceCode)
                    .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                    .build()
                val req = Request.Builder()
                    .url("https://github.com/login/oauth/access_token")
                    .header("Accept", "application/json")
                    .post(form)
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val obj = JSONObject(body)
                    if (obj.has("access_token")) {
                        return@withContext GitHubResult.Success(obj.getString("access_token"))
                    }
                    val err = obj.optString("error")
                    if (err == "authorization_pending" || err == "slow_down") {
                        return@withContext GitHubResult.Success(null)
                    }
                    GitHubResult.Error(obj.optString("error_description", err.ifBlank { "Authorization failed" }))
                }
            }.getOrElse { GitHubResult.Error(it.message ?: "Network error polling OAuth token") }
        }

    // --- User & Repositories ---
    suspend fun getAuthenticatedUser(tokenOverride: String? = null): GitHubResult<GhUser> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = authedRequest("$apiBase/user", tokenOverride).get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                    }
                    val scopes = resp.header("X-OAuth-Scopes").orEmpty()
                    val obj = JSONObject(body)
                    GitHubResult.Success(
                        GhUser(
                            login = obj.getString("login"),
                            name = obj.optString("name").takeIf { it.isNotBlank() && it != "null" },
                            avatarUrl = obj.optString("avatar_url"),
                            publicRepos = obj.optInt("public_repos", 0),
                            scopes = scopes
                        )
                    )
                }
            }.getOrElse { GitHubResult.Error(it.message ?: "Failed to connect to GitHub") }
        }

    suspend fun listRepos(): GitHubResult<List<GhRepo>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authedRequest("$apiBase/user/repos?sort=updated&per_page=50&affiliation=owner,collaborator").get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                }
                val arr = JSONArray(body)
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val ownerObj = o.getJSONObject("owner")
                        add(
                            GhRepo(
                                id = o.getLong("id"),
                                name = o.getString("name"),
                                fullName = o.getString("full_name"),
                                owner = ownerObj.getString("login"),
                                defaultBranch = o.optString("default_branch", "main"),
                                isPrivate = o.optBoolean("private", false),
                                description = o.optString("description").takeUnless { it == "null" }.orEmpty(),
                                language = o.optString("language").takeUnless { it == "null" }.orEmpty(),
                                updatedAt = o.optString("updated_at")
                            )
                        )
                    }
                }
                GitHubResult.Success(list)
            }
        }.getOrElse { GitHubResult.Error(it.message ?: "Failed to list repositories") }
    }

    suspend fun listBranches(owner: String, repo: String): GitHubResult<List<GhBranch>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = authedRequest("$apiBase/repos/$owner/$repo/branches?per_page=50").get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                    }
                    val arr = JSONArray(body)
                    val branches = buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            add(GhBranch(o.getString("name"), o.getJSONObject("commit").getString("sha")))
                        }
                    }
                    GitHubResult.Success(branches)
                }
            }.getOrElse { GitHubResult.Error(it.message ?: "Failed to load branches") }
        }

    suspend fun createBranch(owner: String, repo: String, newBranch: String, fromSha: String): GitHubResult<GhBranch> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject()
                    .put("ref", "refs/heads/$newBranch")
                    .put("sha", fromSha)
                val req = authedRequest("$apiBase/repos/$owner/$repo/git/refs")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                    }
                    GitHubResult.Success(GhBranch(newBranch, fromSha))
                }
            }.getOrElse { GitHubResult.Error(it.message ?: "Failed to create branch") }
        }

    suspend fun listCommits(owner: String, repo: String, branch: String, path: String? = null): GitHubResult<List<GhCommit>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pathParam = if (!path.isNullOrBlank()) "&path=${java.net.URLEncoder.encode(path, "UTF-8")}" else ""
                val req = authedRequest("$apiBase/repos/$owner/$repo/commits?sha=$branch&per_page=25$pathParam").get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                    }
                    val arr = JSONArray(body)
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            val c = o.getJSONObject("commit")
                            val author = c.optJSONObject("author")
                            add(
                                GhCommit(
                                    sha = o.getString("sha"),
                                    message = c.optString("message").lineSequence().firstOrNull().orEmpty(),
                                    author = author?.optString("name").orEmpty(),
                                    date = author?.optString("date").orEmpty()
                                )
                            )
                        }
                    }
                    GitHubResult.Success(list)
                }
            }.getOrElse { GitHubResult.Error(it.message ?: "Failed to load commits") }
        }

    suspend fun downloadZipball(
        owner: String,
        repo: String,
        branch: String,
        onStream: (InputStream, String?) -> Unit
    ): GitHubResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authedRequest("$apiBase/repos/$owner/$repo/zipball/$branch").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    return@withContext GitHubResult.Error(parseError(resp.code, err), resp.code)
                }
                val stream = resp.body?.byteStream()
                    ?: return@withContext GitHubResult.Error("Empty response stream from GitHub")
                onStream(stream, resp.header("ETag"))
                GitHubResult.Success(Unit)
            }
        }.getOrElse { GitHubResult.Error(it.message ?: "Failed to download repository archive") }
    }

    /**
     * Pushes a single file (such as .github/workflows/apkjet-build.yml) safely via Contents API.
     */
    suspend fun putSingleFile(
        owner: String,
        repo: String,
        branch: String,
        repoPath: String,
        content: String,
        message: String
    ): GitHubResult<String> = withContext(Dispatchers.IO) {
        runCatching {
            // Check existing SHA so we update cleanly instead of failing with 422
            val getReq = authedRequest("$apiBase/repos/$owner/$repo/contents/$repoPath?ref=$branch").get().build()
            val existingSha = client.newCall(getReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    JSONObject(resp.body?.string().orEmpty()).optString("sha").takeIf { it.isNotBlank() }
                } else null
            }

            val payload = JSONObject()
                .put("message", message)
                .put("content", Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
                .put("branch", branch)
            if (existingSha != null) payload.put("sha", existingSha)

            val putReq = authedRequest("$apiBase/repos/$owner/$repo/contents/$repoPath")
                .put(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(putReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                }
                val sha = JSONObject(body).optJSONObject("commit")?.optString("sha").orEmpty()
                GitHubResult.Success(sha)
            }
        }.getOrElse { GitHubResult.Error(it.message ?: "Failed to upload file to GitHub") }
    }

    /**
     * Atomic multi-file commit & push via Git Data API with fast-forward conflict guard.
     * Verifies expectedParentSha matches remote HEAD before creating the commit.
     */
    suspend fun commitAndPush(
        owner: String,
        repo: String,
        branch: String,
        expectedParentSha: String?,
        message: String,
        filesToUpsert: List<Pair<String, File>>,
        pathsToDelete: List<String>
    ): GitHubResult<GhPushSummary> = withContext(Dispatchers.IO) {
        runCatching {
            // 1. Read remote branch HEAD
            val refReq = authedRequest("$apiBase/repos/$owner/$repo/git/ref/heads/$branch").get().build()
            val headSha = client.newCall(refReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                }
                JSONObject(body).getJSONObject("object").getString("sha")
            }

            if (!expectedParentSha.isNullOrBlank() && expectedParentSha != headSha) {
                return@withContext GitHubResult.Error(
                    "Remote branch '$branch' has new commits (${headSha.take(7)}). Pull & compare first to avoid overwriting remote work.",
                    409
                )
            }

            // 2. Get base tree SHA
            val commitReq = authedRequest("$apiBase/repos/$owner/$repo/git/commits/$headSha").get().build()
            val baseTreeSha = client.newCall(commitReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                }
                JSONObject(body).getJSONObject("tree").getString("sha")
            }

            // 3. Upload blobs & build tree entries
            val treeArray = JSONArray()
            for ((relPath, file) in filesToUpsert) {
                if (!file.exists() || !file.isFile) continue
                val bytes = file.readBytes()
                val blobPayload = JSONObject()
                    .put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    .put("encoding", "base64")
                val blobReq = authedRequest("$apiBase/repos/$owner/$repo/git/blobs")
                    .post(blobPayload.toString().toRequestBody(jsonMediaType))
                    .build()
                val blobSha = client.newCall(blobReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext GitHubResult.Error("Blob upload failed for $relPath: ${parseError(resp.code, body)}", resp.code)
                    }
                    JSONObject(body).getString("sha")
                }
                treeArray.put(
                    JSONObject()
                        .put("path", relPath)
                        .put("mode", "100644")
                        .put("type", "blob")
                        .put("sha", blobSha)
                )
            }

            for (delPath in pathsToDelete) {
                treeArray.put(
                    JSONObject()
                        .put("path", delPath)
                        .put("mode", "100644")
                        .put("type", "blob")
                        .put("sha", JSONObject.NULL)
                )
            }

            // 4. Create new tree
            val treePayload = JSONObject()
                .put("base_tree", baseTreeSha)
                .put("tree", treeArray)
            val treeReq = authedRequest("$apiBase/repos/$owner/$repo/git/trees")
                .post(treePayload.toString().toRequestBody(jsonMediaType))
                .build()
            val newTreeSha = client.newCall(treeReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                }
                JSONObject(body).getString("sha")
            }

            // 5. Create commit
            val newCommitPayload = JSONObject()
                .put("message", message)
                .put("tree", newTreeSha)
                .put("parents", JSONArray().put(headSha))
            val newCommitReq = authedRequest("$apiBase/repos/$owner/$repo/git/commits")
                .post(newCommitPayload.toString().toRequestBody(jsonMediaType))
                .build()
            val newCommitSha = client.newCall(newCommitReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                }
                JSONObject(body).getString("sha")
            }

            // 6. Fast-forward branch ref (force = false prevents overwriting remote history!)
            val updateRefPayload = JSONObject()
                .put("sha", newCommitSha)
                .put("force", false)
            val updateRefReq = authedRequest("$apiBase/repos/$owner/$repo/git/refs/heads/$branch")
                .patch(updateRefPayload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(updateRefReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                }
            }

            GitHubResult.Success(
                GhPushSummary(
                    commitSha = newCommitSha,
                    filesUpdated = filesToUpsert.size,
                    filesDeleted = pathsToDelete.size,
                    branch = branch
                )
            )
        }.getOrElse { GitHubResult.Error(it.message ?: "Push failed") }
    }

    // --- GitHub Actions Workflows & Remote APK Builder ---
    suspend fun listWorkflows(owner: String, repo: String): GitHubResult<List<GhWorkflow>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = authedRequest("$apiBase/repos/$owner/$repo/actions/workflows").get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                    }
                    val arr = JSONObject(body).optJSONArray("workflows") ?: JSONArray()
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            add(
                                GhWorkflow(
                                    id = o.getLong("id"),
                                    name = o.getString("name"),
                                    path = o.getString("path"),
                                    state = o.getString("state")
                                )
                            )
                        }
                    }
                    GitHubResult.Success(list)
                }
            }.getOrElse { GitHubResult.Error(it.message ?: "Failed to list workflows") }
        }

    suspend fun triggerWorkflowDispatch(
        owner: String,
        repo: String,
        workflowIdOrFile: String,
        ref: String,
        inputs: Map<String, String>
    ): GitHubResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("ref", ref)
                .put("inputs", JSONObject(inputs))
            val req = authedRequest("$apiBase/repos/$owner/$repo/actions/workflows/$workflowIdOrFile/dispatches")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    return@withContext GitHubResult.Error(parseError(resp.code, err), resp.code)
                }
                GitHubResult.Success(Unit)
            }
        }.getOrElse { GitHubResult.Error(it.message ?: "Failed to dispatch GitHub Actions build") }
    }

    suspend fun listWorkflowRuns(owner: String, repo: String, perPage: Int = 15): GitHubResult<List<GhWorkflowRun>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = authedRequest("$apiBase/repos/$owner/$repo/actions/runs?per_page=$perPage").get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                    }
                    val arr = JSONObject(body).optJSONArray("workflow_runs") ?: JSONArray()
                    val runs = buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            add(
                                GhWorkflowRun(
                                    id = o.getLong("id"),
                                    name = o.optString("name", "Build"),
                                    runNumber = o.optInt("run_number", 0),
                                    status = o.optString("status", "queued"),
                                    conclusion = o.optString("conclusion").takeIf { it.isNotBlank() && it != "null" },
                                    headBranch = o.optString("head_branch", "main"),
                                    headSha = o.optString("head_sha", ""),
                                    htmlUrl = o.optString("html_url", ""),
                                    createdAt = o.optString("created_at", ""),
                                    updatedAt = o.optString("updated_at", "")
                                )
                            )
                        }
                    }
                    GitHubResult.Success(runs)
                }
            }.getOrElse { GitHubResult.Error(it.message ?: "Failed to retrieve workflow runs") }
        }

    suspend fun getRunJobs(owner: String, repo: String, runId: Long): GitHubResult<List<GhWorkflowJob>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = authedRequest("$apiBase/repos/$owner/$repo/actions/runs/$runId/jobs").get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                    }
                    val arr = JSONObject(body).optJSONArray("jobs") ?: JSONArray()
                    val jobs = buildList {
                        for (i in 0 until arr.length()) {
                            val j = arr.getJSONObject(i)
                            val stepsArr = j.optJSONArray("steps") ?: JSONArray()
                            val steps = buildList {
                                for (k in 0 until stepsArr.length()) {
                                    val s = stepsArr.getJSONObject(k)
                                    add(
                                        GhWorkflowStep(
                                            name = s.optString("name"),
                                            status = s.optString("status"),
                                            conclusion = s.optString("conclusion").takeIf { it.isNotBlank() && it != "null" },
                                            number = s.optInt("number", k + 1)
                                        )
                                    )
                                }
                            }
                            add(
                                GhWorkflowJob(
                                    id = j.getLong("id"),
                                    name = j.optString("name"),
                                    status = j.optString("status"),
                                    conclusion = j.optString("conclusion").takeIf { it.isNotBlank() && it != "null" },
                                    steps = steps
                                )
                            )
                        }
                    }
                    GitHubResult.Success(jobs)
                }
            }.getOrElse { GitHubResult.Error(it.message ?: "Failed to fetch job details") }
        }

    suspend fun downloadRunLogsText(owner: String, repo: String, runId: Long): GitHubResult<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = authedRequest("$apiBase/repos/$owner/$repo/actions/runs/$runId/logs").get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val err = resp.body?.string().orEmpty()
                        return@withContext GitHubResult.Error(parseError(resp.code, err), resp.code)
                    }
                    val stream = resp.body?.byteStream()
                        ?: return@withContext GitHubResult.Error("No log stream returned")
                    val sb = StringBuilder()
                    ZipInputStream(stream).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null && sb.length < 180_000) {
                            if (!entry.isDirectory && entry.name.endsWith(".txt")) {
                                sb.append("\n=== ").append(entry.name).append(" ===\n")
                                val text = zis.bufferedReader().readText()
                                val tail = if (text.length > 20_000) "...[truncated]...\n" + text.takeLast(20_000) else text
                                sb.append(tail)
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                    GitHubResult.Success(sb.toString().ifBlank { "No text logs found for this run." })
                }
            }.getOrElse { GitHubResult.Error(it.message ?: "Failed to download logs") }
        }

    suspend fun listRunArtifacts(owner: String, repo: String, runId: Long): GitHubResult<List<GhArtifact>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = authedRequest("$apiBase/repos/$owner/$repo/actions/runs/$runId/artifacts").get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext GitHubResult.Error(parseError(resp.code, body), resp.code)
                    }
                    val arr = JSONObject(body).optJSONArray("artifacts") ?: JSONArray()
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            add(
                                GhArtifact(
                                    id = o.getLong("id"),
                                    name = o.getString("name"),
                                    sizeInBytes = o.optLong("size_in_bytes", 0L),
                                    expired = o.optBoolean("expired", false),
                                    archiveDownloadUrl = o.optString("archive_download_url", ""),
                                    createdAt = o.optString("created_at", "")
                                )
                            )
                        }
                    }
                    GitHubResult.Success(list)
                }
            }.getOrElse { GitHubResult.Error(it.message ?: "Failed to list artifacts") }
        }

    /**
     * Downloads a GitHub Actions artifact ZIP and extracts any APK/AAB files securely
     * into destinationDir (with path traversal protection).
     */
    suspend fun downloadAndExtractArtifact(
        owner: String,
        repo: String,
        artifactId: Long,
        destinationDir: File
    ): GitHubResult<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            destinationDir.mkdirs()
            val req = authedRequest("$apiBase/repos/$owner/$repo/actions/artifacts/$artifactId/zip").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    return@withContext GitHubResult.Error(parseError(resp.code, err), resp.code)
                }
                val stream = resp.body?.byteStream()
                    ?: return@withContext GitHubResult.Error("Artifact archive stream is empty")

                val extractedFiles = mutableListOf<File>()
                val canonicalDest = destinationDir.canonicalFile
                val prefix = canonicalDest.path + File.separator
                val buffer = ByteArray(8192)

                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name.replace('\\', '/')
                        if (!entry.isDirectory && (name.endsWith(".apk", true) || name.endsWith(".aab", true))) {
                            val cleanBase = name.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            val outFile = File(canonicalDest, "${System.currentTimeMillis()}_$cleanBase").canonicalFile
                            if (!outFile.path.startsWith(prefix)) {
                                throw SecurityException("Unsafe artifact filename blocked: $name")
                            }
                            var total = 0L
                            FileOutputStream(outFile).use { fos ->
                                var read = zis.read(buffer)
                                while (read != -1) {
                                    total += read
                                    if (total > 350L * 1024L * 1024L) {
                                        outFile.delete()
                                        throw SecurityException("Artifact exceeds 350 MB limit")
                                    }
                                    fos.write(buffer, 0, read)
                                    read = zis.read(buffer)
                                }
                            }
                            extractedFiles.add(outFile)
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                if (extractedFiles.isEmpty()) {
                    return@withContext GitHubResult.Error("Artifact archive did not contain any .apk or .aab files.")
                }
                GitHubResult.Success(extractedFiles)
            }
        }.getOrElse { GitHubResult.Error(it.message ?: "Artifact download failed") }
    }

    private fun parseError(code: Int, body: String): String {
        val msg = runCatching { JSONObject(body).optString("message") }.getOrDefault("")
        return when (code) {
            401 -> "Authentication failed (401). Check your GitHub token or reconnect."
            403 -> "Access denied / rate limited (403): ${msg.ifBlank { "Verify repo & workflow scopes" }}"
            404 -> "Not found (404): ${msg.ifBlank { "Repository, branch, or workflow missing" }}"
            409 -> "Conflict (409): ${msg.ifBlank { "Remote branch changed" }}"
            422 -> "Validation error (422): ${msg.ifBlank { "Invalid request parameters" }}"
            else -> "GitHub API error ($code): ${msg.ifBlank { "Request failed" }}"
        }
    }
}
