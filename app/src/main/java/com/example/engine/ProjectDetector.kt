package com.example.engine

import com.example.data.DetectedProjectInfo
import com.example.data.ProjectType
import java.io.File

/**
 * Inspects an extracted project directory to determine language, framework,
 * Android SDK versions, package name, build system, and GitHub Actions workflow presence.
 */
object ProjectDetector {
    fun detect(projectDir: File): DetectedProjectInfo {
        if (!projectDir.exists() || !projectDir.isDirectory) {
            return DetectedProjectInfo(
                type = ProjectType.UNKNOWN,
                detectedLanguage = "Unknown",
                buildSystem = "Unknown",
                packageName = "",
                versionName = "1.0.0",
                versionCode = 1,
                compileSdk = 36,
                targetSdk = 36,
                minSdk = 24,
                hasGradleWrapper = false,
                hasWorkflowFile = false,
                fileCount = 0,
                totalBytes = 0L
            )
        }

        val allFiles = projectDir.walkTopDown().filter { it.isFile }.toList()
        val relPaths = allFiles.map { it.relativeTo(projectDir).path.replace('\\', '/') }.toSet()
        val totalBytes = allFiles.sumOf { it.length() }

        val hasPubspec = relPaths.contains("pubspec.yaml")
        val hasPackageJson = relPaths.contains("package.json")
        val hasGradleKts = relPaths.any { it.endsWith("build.gradle.kts") }
        val hasGradleGroovy = relPaths.any { it.endsWith("build.gradle") }
        val hasGradleWrapper = relPaths.contains("gradlew")
        val hasWorkflowFile = relPaths.any {
            it.startsWith(".github/workflows/") && (it.endsWith(".yml") || it.endsWith(".yaml"))
        }
        val hasKt = relPaths.any { it.endsWith(".kt") }
        val hasJava = relPaths.any { it.endsWith(".java") }
        val hasHtml = relPaths.any { it.endsWith("index.html") }
        val hasPython = relPaths.any { it.endsWith(".py") }
        val hasBuildozer = relPaths.contains("buildozer.spec")

        val packageJsonText = if (hasPackageJson) {
            readSafe(File(projectDir, "package.json"))
        } else ""

        val isReactNative = hasPackageJson && (
            packageJsonText.contains("\"react-native\"") ||
                relPaths.any { it.startsWith("android/app/build.gradle") }
            )

        val type = when {
            hasPubspec -> ProjectType.FLUTTER
            isReactNative -> ProjectType.REACT_NATIVE
            (hasGradleKts || hasGradleGroovy) && hasKt -> ProjectType.ANDROID_KOTLIN
            (hasGradleKts || hasGradleGroovy) && hasJava -> ProjectType.ANDROID_JAVA
            hasGradleKts || hasGradleGroovy -> ProjectType.ANDROID_KOTLIN
            hasBuildozer || (hasPython && !hasHtml) -> ProjectType.PYTHON_ANDROID
            hasHtml -> ProjectType.HTML_WEB
            else -> ProjectType.UNKNOWN
        }

        val language = when (type) {
            ProjectType.ANDROID_KOTLIN -> "Kotlin"
            ProjectType.ANDROID_JAVA -> "Java"
            ProjectType.FLUTTER -> "Dart"
            ProjectType.REACT_NATIVE -> "TypeScript / JS"
            ProjectType.HTML_WEB -> "HTML / CSS / JS"
            ProjectType.PYTHON_ANDROID -> "Python"
            ProjectType.UNKNOWN -> if (hasKt) "Kotlin" else if (hasJava) "Java" else "Mixed"
        }

        val buildSystem = when (type) {
            ProjectType.ANDROID_KOTLIN, ProjectType.ANDROID_JAVA ->
                if (hasGradleKts) "Gradle (Kotlin DSL)" else "Gradle (Groovy)"
            ProjectType.FLUTTER -> "Flutter SDK"
            ProjectType.REACT_NATIVE -> "Node.js + Gradle"
            ProjectType.HTML_WEB -> if (hasPackageJson) "Vite / npm" else "Static Web"
            ProjectType.PYTHON_ANDROID -> if (hasBuildozer) "Buildozer" else "Python"
            ProjectType.UNKNOWN -> "Custom"
        }

        val gradleFile = allFiles.firstOrNull {
            it.name == "build.gradle.kts" && it.parentFile?.name == "app"
        } ?: allFiles.firstOrNull {
            it.name == "build.gradle" && it.parentFile?.name == "app"
        } ?: allFiles.firstOrNull {
            it.name == "build.gradle.kts" || it.name == "build.gradle"
        }
        val gradleText = gradleFile?.let { readSafe(it) }.orEmpty()

        val manifestFile = allFiles.firstOrNull { it.name == "AndroidManifest.xml" }
        val manifestText = manifestFile?.let { readSafe(it) }.orEmpty()

        val packageName = extractRegex(gradleText, """applicationId\s*[=]?\s*["']([^"']+)["']""")
            ?: extractRegex(gradleText, """namespace\s*[=]?\s*["']([^"']+)["']""")
            ?: extractRegex(manifestText, """package\s*=\s*["']([^"']+)["']""")
            ?: ""

        val versionName = extractRegex(gradleText, """versionName\s*[=]?\s*["']([^"']+)["']""")
            ?: "1.0.0"

        val versionCode = extractRegex(gradleText, """versionCode\s*[=]?\s*(\d+)""")?.toIntOrNull() ?: 1
        val compileSdk = extractRegex(gradleText, """compileSdk\s*(?:=\s*|\s+)(\d+)""")?.toIntOrNull()
            ?: extractRegex(gradleText, """release\((\d+)\)""")?.toIntOrNull()
            ?: 36
        val targetSdk = extractRegex(gradleText, """targetSdk\s*(?:=\s*|\s+)(\d+)""")?.toIntOrNull() ?: 36
        val minSdk = extractRegex(gradleText, """minSdk\s*(?:=\s*|\s+)(\d+)""")?.toIntOrNull() ?: 24

        return DetectedProjectInfo(
            type = type,
            detectedLanguage = language,
            buildSystem = buildSystem,
            packageName = packageName,
            versionName = versionName,
            versionCode = versionCode,
            compileSdk = compileSdk,
            targetSdk = targetSdk,
            minSdk = minSdk,
            hasGradleWrapper = hasGradleWrapper,
            hasWorkflowFile = hasWorkflowFile,
            fileCount = allFiles.size,
            totalBytes = totalBytes
        )
    }

    private fun readSafe(file: File): String = runCatching {
        if (file.length() > 512_000) file.readText().take(512_000) else file.readText()
    }.getOrDefault("")

    private fun extractRegex(text: String, pattern: String): String? =
        Regex(pattern).find(text)?.groupValues?.getOrNull(1)
}
