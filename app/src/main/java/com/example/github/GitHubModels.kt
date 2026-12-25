package com.example.github

data class GhUser(
    val login: String,
    val name: String? = null,
    val avatarUrl: String = "",
    val publicRepos: Int = 0,
    val scopes: String = ""
)

data class GhRepo(
    val id: Long,
    val name: String,
    val fullName: String,
    val owner: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val description: String,
    val language: String,
    val updatedAt: String
)

data class GhBranch(
    val name: String,
    val sha: String
)

data class GhCommit(
    val sha: String,
    val message: String,
    val author: String,
    val date: String
)

data class GhWorkflow(
    val id: Long,
    val name: String,
    val path: String,
    val state: String
)

data class GhWorkflowStep(
    val name: String,
    val status: String,
    val conclusion: String?,
    val number: Int
)

data class GhWorkflowJob(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    val steps: List<GhWorkflowStep>
)

data class GhWorkflowRun(
    val id: Long,
    val name: String,
    val runNumber: Int,
    val status: String,
    val conclusion: String?,
    val headBranch: String,
    val headSha: String,
    val htmlUrl: String,
    val createdAt: String,
    val updatedAt: String
)

data class GhArtifact(
    val id: Long,
    val name: String,
    val sizeInBytes: Long,
    val expired: Boolean,
    val archiveDownloadUrl: String,
    val createdAt: String
)

data class GhDeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresIn: Int,
    val interval: Int
)

data class GhPushSummary(
    val commitSha: String,
    val filesUpdated: Int,
    val filesDeleted: Int,
    val branch: String
)

sealed class GitHubResult<out T> {
    data class Success<T>(val data: T) : GitHubResult<T>()
    data class Error(val message: String, val code: Int = -1) : GitHubResult<Nothing>()
}
