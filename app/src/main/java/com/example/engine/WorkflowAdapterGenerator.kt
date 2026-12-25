package com.example.engine

import com.example.data.BuildType
import com.example.data.ProjectType

/**
 * Independent build adapters generating real GitHub Actions workflows for remote
 * Ubuntu Linux runners using Android SDK 36 & Build Tools 36.
 * Keystore credentials are never written to source or logs — they reference GitHub Secrets only.
 */
object WorkflowAdapterGenerator {

    const val WORKFLOW_PATH = ".github/workflows/apkjet-build.yml"

    fun generateWorkflowYaml(
        projectType: ProjectType,
        compileSdk: Int = 36,
        buildToolsVersion: String = "36.0.0",
        javaVersion: String = "17",
        defaultBuildType: BuildType = BuildType.DEBUG_APK,
        customGradleTask: String? = null
    ): String {
        val task = customGradleTask?.takeIf { it.isNotBlank() } ?: defaultBuildType.defaultGradleTask
        return when (projectType) {
            ProjectType.FLUTTER -> flutterWorkflow(compileSdk, javaVersion, task)
            ProjectType.REACT_NATIVE -> reactNativeWorkflow(compileSdk, buildToolsVersion, javaVersion, task)
            ProjectType.HTML_WEB -> webCheckWorkflow()
            ProjectType.PYTHON_ANDROID -> pythonAndroidWorkflow()
            ProjectType.ANDROID_KOTLIN,
            ProjectType.ANDROID_JAVA,
            ProjectType.UNKNOWN -> androidGradleWorkflow(compileSdk, buildToolsVersion, javaVersion, task)
        }
    }

    private fun androidGradleWorkflow(
        compileSdk: Int,
        buildToolsVersion: String,
        javaVersion: String,
        defaultTask: String
    ): String = """
name: APKJet Build

on:
  workflow_dispatch:
    inputs:
      build_type:
        description: 'Build type (debug, release, aab)'
        required: true
        default: 'debug'
      gradle_task:
        description: 'Gradle task to execute'
        required: false
        default: '$defaultTask'
      compile_sdk:
        description: 'Android compileSdk version'
        required: false
        default: '$compileSdk'

permissions:
  contents: read

jobs:
  build-android:
    name: Build Android SDK $compileSdk
    runs-on: ubuntu-latest
    timeout-minutes: 30

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK $javaVersion
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '$javaVersion'

      - name: Setup Android SDK $compileSdk
        uses: android-actions/setup-android@v3
        with:
          packages: 'platforms;android-${'$'}{{ github.event.inputs.compile_sdk || '$compileSdk' }} build-tools;$buildToolsVersion'

      - name: Setup Gradle cache
        uses: gradle/actions/setup-gradle@v4

      - name: Grant gradlew execute permission
        run: chmod +x ./gradlew

      - name: Decode release keystore (if configured)
        if: github.event.inputs.build_type == 'release' || github.event.inputs.build_type == 'aab'
        env:
          KEYSTORE_B64: ${'$'}{{ secrets.ANDROID_KEYSTORE_BASE64 }}
        run: |
          if [ -n "${'$'}KEYSTORE_B64" ]; then
            echo "${'$'}KEYSTORE_B64" | base64 --decode > "${'$'}RUNNER_TEMP/release-upload.jks"
            echo "KEYSTORE_PATH=${'$'}RUNNER_TEMP/release-upload.jks" >> "${'$'}GITHUB_ENV"
          fi

      - name: Run Gradle build
        env:
          STORE_PASSWORD: ${'$'}{{ secrets.ANDROID_STORE_PASSWORD }}
          KEY_PASSWORD: ${'$'}{{ secrets.ANDROID_KEY_PASSWORD }}
          KEY_ALIAS: ${'$'}{{ secrets.ANDROID_KEY_ALIAS }}
        run: |
          TASK="${'$'}{{ github.event.inputs.gradle_task || '$defaultTask' }}"
          ./gradlew "${'$'}TASK" --stacktrace --no-daemon

      - name: Upload APK / AAB artifacts
        uses: actions/upload-artifact@v4
        with:
          name: apkjet-output-${'$'}{{ github.event.inputs.build_type || 'debug' }}-${'$'}{{ github.run_number }}
          path: |
            app/build/outputs/apk/**/*.apk
            app/build/outputs/bundle/**/*.aab
          if-no-files-found: error
          retention-days: 14

      - name: Clean sensitive temporary files
        if: always()
        run: rm -f "${'$'}RUNNER_TEMP/release-upload.jks"
""".trimIndent()

    private fun flutterWorkflow(compileSdk: Int, javaVersion: String, defaultTask: String): String = """
name: APKJet Build

on:
  workflow_dispatch:
    inputs:
      build_type:
        description: 'Build type (debug, release, aab)'
        required: true
        default: 'debug'

permissions:
  contents: read

jobs:
  build-flutter:
    name: Build Flutter Android (SDK $compileSdk)
    runs-on: ubuntu-latest
    timeout-minutes: 35

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK $javaVersion
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '$javaVersion'

      - name: Setup Flutter SDK
        uses: subosito/flutter-action@v2
        with:
          channel: 'stable'
          cache: true

      - name: Install dependencies
        run: flutter pub get

      - name: Build Android output
        run: |
          if [ "${'$'}{{ github.event.inputs.build_type }}" = "aab" ]; then
            flutter build appbundle --release
          elif [ "${'$'}{{ github.event.inputs.build_type }}" = "release" ]; then
            flutter build apk --release
          else
            flutter build apk --debug
          fi

      - name: Upload APK / AAB artifacts
        uses: actions/upload-artifact@v4
        with:
          name: apkjet-flutter-${'$'}{{ github.event.inputs.build_type || 'debug' }}-${'$'}{{ github.run_number }}
          path: |
            build/app/outputs/flutter-apk/*.apk
            build/app/outputs/bundle/release/*.aab
          if-no-files-found: error
          retention-days: 14
""".trimIndent()

    private fun reactNativeWorkflow(
        compileSdk: Int,
        buildToolsVersion: String,
        javaVersion: String,
        defaultTask: String
    ): String = """
name: APKJet Build

on:
  workflow_dispatch:
    inputs:
      build_type:
        description: 'Build type (debug, release, aab)'
        required: true
        default: 'debug'

permissions:
  contents: read

jobs:
  build-react-native:
    name: Build React Native Android (SDK $compileSdk)
    runs-on: ubuntu-latest
    timeout-minutes: 40

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Setup Node.js 20
        uses: actions/setup-node@v4
        with:
          node-version: '20'
          cache: 'npm'

      - name: Set up JDK $javaVersion
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '$javaVersion'

      - name: Setup Android SDK $compileSdk
        uses: android-actions/setup-android@v3
        with:
          packages: 'platforms;android-$compileSdk build-tools;$buildToolsVersion'

      - name: Install JS dependencies
        run: npm ci || npm install

      - name: Build Android output
        working-directory: android
        run: |
          chmod +x ./gradlew
          ./gradlew $defaultTask --no-daemon

      - name: Upload APK / AAB artifacts
        uses: actions/upload-artifact@v4
        with:
          name: apkjet-rn-${'$'}{{ github.event.inputs.build_type || 'debug' }}-${'$'}{{ github.run_number }}
          path: |
            android/app/build/outputs/apk/**/*.apk
            android/app/build/outputs/bundle/**/*.aab
          if-no-files-found: error
          retention-days: 14
""".trimIndent()

    private fun webCheckWorkflow(): String = """
name: APKJet Build

on:
  workflow_dispatch:

permissions:
  contents: read

jobs:
  build-web:
    name: Build Web Bundle
    runs-on: ubuntu-latest
    timeout-minutes: 15

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Setup Node.js 20
        if: hashFiles('package.json') != ''
        uses: actions/setup-node@v4
        with:
          node-version: '20'

      - name: Install & Build
        if: hashFiles('package.json') != ''
        run: |
          npm install
          npm run build

      - name: Upload Web bundle artifact
        uses: actions/upload-artifact@v4
        with:
          name: apkjet-web-${'$'}{{ github.run_number }}
          path: |
            dist/**
            index.html
          retention-days: 14
""".trimIndent()

    private fun pythonAndroidWorkflow(): String = """
name: APKJet Build

on:
  workflow_dispatch:

permissions:
  contents: read

jobs:
  build-python-android:
    name: Build Python Android (Buildozer)
    runs-on: ubuntu-latest
    timeout-minutes: 45

    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Build APK via Buildozer
        run: |
          pip install --upgrade buildozer cython
          buildozer android debug

      - name: Upload APK artifact
        uses: actions/upload-artifact@v4
        with:
          name: apkjet-python-${'$'}{{ github.run_number }}
          path: bin/*.apk
          if-no-files-found: error
          retention-days: 14
""".trimIndent()
}
