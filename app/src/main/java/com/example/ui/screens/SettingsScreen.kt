package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.androidbridge.ApkBridge
import com.example.data.AppPreferences
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun SettingsScreen(
    prefs: AppPreferences,
    githubConnected: Boolean,
    storageBytes: Long,
    onOpenGitHubConnect: () -> Unit,
    onDisconnectGitHub: () -> Unit,
    onOpenTermux: () -> Unit,
    onOpenAiCoding: () -> Unit,
    onSaveSdkDefaults: (compileSdk: Int, targetSdk: Int, minSdk: Int, javaVersion: String) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onClearCache: () -> Unit
) {
    var compileSdk by remember(prefs.defaultCompileSdk) { mutableStateOf(prefs.defaultCompileSdk.toString()) }
    var targetSdk by remember(prefs.defaultTargetSdk) { mutableStateOf(prefs.defaultTargetSdk.toString()) }
    var minSdk by remember(prefs.defaultMinSdk) { mutableStateOf(prefs.defaultMinSdk.toString()) }
    var javaVersion by remember(prefs.defaultJavaVersion) { mutableStateOf(prefs.defaultJavaVersion) }
    var showSetupGuide by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineMedium)
                Text("APKJet workspace configuration & security", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // GitHub Account
        item {
            APKJetSurfaceCard {
                SectionHeader(title = "GitHub account & permissions")
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (githubConnected && prefs.githubUsername.isNotBlank()) "Connected as @${prefs.githubUsername}"
                            else if (githubConnected) "Connected to GitHub"
                            else "Not connected",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            if (githubConnected) "Scopes: ${prefs.githubScopes.ifBlank { "fine-grained / OAuth" }}"
                            else "Encrypted with Android Keystore AES-256-GCM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (githubConnected) {
                        OutlinedButton(
                            onClick = onDisconnectGitHub,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusDeleted),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_disconnect_github")
                        ) { Text("Revoke") }
                    } else {
                        Button(
                            onClick = onOpenGitHubConnect,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_connect_github")
                        ) { Text("Connect") }
                    }
                }
            }
        }

        // Android SDK 36 Defaults
        item {
            APKJetSurfaceCard {
                SectionHeader(title = "Android SDK Build Preferences")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = compileSdk,
                        onValueChange = { compileSdk = it.filter(Char::isDigit).take(2) },
                        label = { Text("compileSdk") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = targetSdk,
                        onValueChange = { targetSdk = it.filter(Char::isDigit).take(2) },
                        label = { Text("targetSdk") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minSdk,
                        onValueChange = { minSdk = it.filter(Char::isDigit).take(2) },
                        label = { Text("minSdk") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = javaVersion,
                        onValueChange = { javaVersion = it.filter(Char::isDigit).take(2) },
                        label = { Text("JDK") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onSaveSdkDefaults(
                            compileSdk.toIntOrNull()?.coerceIn(24, 37) ?: 36,
                            targetSdk.toIntOrNull()?.coerceIn(24, 37) ?: 36,
                            minSdk.toIntOrNull()?.coerceIn(21, 36) ?: 24,
                            javaVersion.ifBlank { "17" }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_save_sdk_button")
                ) { Text("Save Build Defaults") }
            }
        }

        // Storage & Cache
        item {
            APKJetSurfaceCard {
                SectionHeader(title = "Storage management")
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(ApkBridge.formatBytes(storageBytes), style = MaterialTheme.typography.titleMedium)
                        Text("Projects, snapshots, APKs & staging", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(
                        onClick = onClearCache,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Clear Temp") }
                }
            }
        }

        // Integrations & Appearance
        item {
            APKJetSurfaceCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                SettingsRow(Icons.Outlined.Terminal, "Termux & Cloudflare CLI", "Launch Termux & copy commands", onOpenTermux)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsRow(Icons.Outlined.AutoAwesome, "AI Coding Shortcuts", "Claude AI & Google AI Studio workflow", onOpenAiCoding)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsRow(Icons.Outlined.MenuBook, "External Setup Guide", "GitHub OAuth, Signing Secrets, Cloudflare & MongoDB") { showSetupGuide = true }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.DarkMode, null, tint = MaterialTheme.colorScheme.onSurface)
                        Column {
                            Text("Dark Developer Theme", style = MaterialTheme.typography.titleSmall)
                            Text("#212121 canvas · #303030 surfaces", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(checked = prefs.darkTheme, onCheckedChange = onToggleDarkTheme)
                }
            }
        }

        // Security Safeguards
        item {
            APKJetSurfaceCard(backgroundColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                SectionHeader(title = "Security safeguards")
                Spacer(Modifier.height(6.dp))
                Text("• GitHub credentials encrypted in Android Keystore (AES-256-GCM) and excluded from cloud backups.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(3.dp))
                Text("• ZIP imports block path traversal, null bytes, and enforce 25 MB/file & 150 MB total extraction limits.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(3.dp))
                Text("• Git pushes use fast-forward checks to protect remote branches from accidental overwrite.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(3.dp))
                Text("• Release signing keys stay in GitHub Actions Secrets, never inside source files or logs.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showSetupGuide) {
        AlertDialog(
            onDismissRequest = { showSetupGuide = false },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Setup Guide") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. GitHub OAuth / Token", style = MaterialTheme.typography.titleSmall)
                    Text("Create a GitHub OAuth App with Device Flow enabled (scopes: repo, workflow, read:user), or connect using a personal access token.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("2. Release APK Signing Secrets", style = MaterialTheme.typography.titleSmall)
                    Text("In your GitHub repo Settings → Secrets → Actions, add ANDROID_KEYSTORE_BASE64, ANDROID_STORE_PASSWORD, ANDROID_KEY_PASSWORD, and ANDROID_KEY_ALIAS.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("3. Cloudflare & MongoDB Backend", style = MaterialTheme.typography.titleSmall)
                    Text("When hosting an optional web companion API, store MONGODB_URI and GITHUB_CLIENT_SECRET inside Cloudflare Workers secrets (npx wrangler secret put) — never inside Android client code.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = { showSetupGuide = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Done")
                }
            }
        )
    }
}

@Composable
private fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
