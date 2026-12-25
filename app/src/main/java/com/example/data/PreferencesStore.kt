package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "apkjet_prefs")

data class AppPreferences(
    val darkTheme: Boolean = true,
    val defaultCompileSdk: Int = 36,
    val defaultTargetSdk: Int = 36,
    val defaultMinSdk: Int = 24,
    val defaultJavaVersion: String = "17",
    val defaultBuildType: String = BuildType.DEBUG_APK.name,
    val termuxExportSubdir: String = "Documents/APKJet",
    val githubUsername: String = "",
    val githubAvatarUrl: String = "",
    val githubScopes: String = "",
    val oauthClientId: String = "",
    val backendApiBaseUrl: String = ""
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val COMPILE_SDK = intPreferencesKey("default_compile_sdk")
        val TARGET_SDK = intPreferencesKey("default_target_sdk")
        val MIN_SDK = intPreferencesKey("default_min_sdk")
        val JAVA_VERSION = stringPreferencesKey("default_java_version")
        val BUILD_TYPE = stringPreferencesKey("default_build_type")
        val TERMUX_SUBDIR = stringPreferencesKey("termux_subdir")
        val GH_USERNAME = stringPreferencesKey("gh_username")
        val GH_AVATAR = stringPreferencesKey("gh_avatar")
        val GH_SCOPES = stringPreferencesKey("gh_scopes")
        val OAUTH_CLIENT_ID = stringPreferencesKey("oauth_client_id")
        val BACKEND_URL = stringPreferencesKey("backend_url")
    }

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            defaultCompileSdk = prefs[Keys.COMPILE_SDK] ?: 36,
            defaultTargetSdk = prefs[Keys.TARGET_SDK] ?: 36,
            defaultMinSdk = prefs[Keys.MIN_SDK] ?: 24,
            defaultJavaVersion = prefs[Keys.JAVA_VERSION] ?: "17",
            defaultBuildType = prefs[Keys.BUILD_TYPE] ?: BuildType.DEBUG_APK.name,
            termuxExportSubdir = prefs[Keys.TERMUX_SUBDIR] ?: "Documents/APKJet",
            githubUsername = prefs[Keys.GH_USERNAME] ?: "",
            githubAvatarUrl = prefs[Keys.GH_AVATAR] ?: "",
            githubScopes = prefs[Keys.GH_SCOPES] ?: "",
            oauthClientId = prefs[Keys.OAUTH_CLIENT_ID] ?: "",
            backendApiBaseUrl = prefs[Keys.BACKEND_URL] ?: ""
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun updateSdkDefaults(compileSdk: Int, targetSdk: Int, minSdk: Int, javaVersion: String) {
        context.dataStore.edit {
            it[Keys.COMPILE_SDK] = compileSdk
            it[Keys.TARGET_SDK] = targetSdk
            it[Keys.MIN_SDK] = minSdk
            it[Keys.JAVA_VERSION] = javaVersion
        }
    }

    suspend fun setDefaultBuildType(buildType: BuildType) {
        context.dataStore.edit { it[Keys.BUILD_TYPE] = buildType.name }
    }

    suspend fun setGithubProfile(username: String, avatarUrl: String, scopes: String) {
        context.dataStore.edit {
            it[Keys.GH_USERNAME] = username
            it[Keys.GH_AVATAR] = avatarUrl
            it[Keys.GH_SCOPES] = scopes
        }
    }

    suspend fun clearGithubProfile() {
        context.dataStore.edit {
            it.remove(Keys.GH_USERNAME)
            it.remove(Keys.GH_AVATAR)
            it.remove(Keys.GH_SCOPES)
        }
    }

    suspend fun setOAuthClientId(clientId: String) {
        context.dataStore.edit { it[Keys.OAUTH_CLIENT_ID] = clientId.trim() }
    }

    suspend fun setBackendUrl(url: String) {
        context.dataStore.edit { it[Keys.BACKEND_URL] = url.trim() }
    }
}
