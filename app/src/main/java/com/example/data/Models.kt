package com.example.data

enum class ProjectType(val displayName: String, val shortLabel: String) {
    ANDROID_KOTLIN("Android Kotlin", "Kotlin"),
    ANDROID_JAVA("Android Java", "Java"),
    FLUTTER("Flutter", "Flutter"),
    REACT_NATIVE("React Native", "RN"),
    HTML_WEB("HTML/CSS/JS", "Web"),
    PYTHON_ANDROID("Python Android", "Python"),
    UNKNOWN("Unknown", "Project")
}

enum class AiSourceTag(val displayName: String) {
    CLAUDE_AI("Claude AI"),
    GOOGLE_AI_STUDIO("Google AI Studio"),
    LOCAL_ZIP("ZIP Import"),
    GITHUB("GitHub"),
    TERMUX("Termux"),
    MANUAL("New Project")
}

enum class BuildType(val displayName: String, val defaultGradleTask: String, val outputExt: String) {
    DEBUG_APK("Debug APK", "assembleDebug", "apk"),
    RELEASE_APK("Release APK", "assembleRelease", "apk"),
    AAB("App Bundle (AAB)", "bundleRelease", "aab")
}

enum class BuildStatus(val displayName: String) {
    IDLE("Ready"),
    QUEUED("Queued"),
    IN_PROGRESS("Building"),
    SUCCESS("Success"),
    FAILURE("Failed"),
    CANCELLED("Cancelled"),
    NEEDS_CONFIG("Needs Setup")
}

enum class FileDiffStatus(val label: String) {
    NEW("NEW"),
    MODIFIED("MODIFIED"),
    DELETED("DELETED"),
    UNCHANGED("UNCHANGED"),
    CONFLICT("CONFLICT"),
    RENAMED_CANDIDATE("RENAME?")
}

enum class DiffResolution(val label: String) {
    PENDING("Pending"),
    ACCEPTED("Accept"),
    REJECTED("Reject"),
    MERGED("Merged")
}

enum class InstallState(val displayName: String) {
    NOT_INSTALLED("Not installed"),
    INSTALL_REQUESTED("Installer opened"),
    INSTALLED("Installed"),
    FAILED("Install failed")
}

enum class TestStatus(val displayName: String) {
    NOT_TESTED("Not tested"),
    TESTING("Testing"),
    PASSED("Passed"),
    FAILED("Failed"),
    NEEDS_MODIFICATION("Needs fix")
}

data class DetectedProjectInfo(
    val type: ProjectType,
    val detectedLanguage: String,
    val buildSystem: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val compileSdk: Int,
    val targetSdk: Int,
    val minSdk: Int,
    val hasGradleWrapper: Boolean,
    val hasWorkflowFile: Boolean,
    val fileCount: Int,
    val totalBytes: Long
)

data class DiffLine(
    val type: Type,
    val oldLineNum: Int?,
    val newLineNum: Int?,
    val content: String
) {
    enum class Type { CONTEXT, ADD, REMOVE }
}
