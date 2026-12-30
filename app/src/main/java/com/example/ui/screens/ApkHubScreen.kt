package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.ApkEntryEntity
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.copyLink
import com.example.ui.components.openExternalLink
import com.example.ui.components.shareLink
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkOnAccent
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LiquidCyan
import com.example.ui.theme.LiquidMint
import com.example.ui.theme.ObsidianElevated

@Composable
fun ApkHubScreen(
    entries: List<ApkEntryEntity>,
    ghFetching: Boolean,
    ghStatus: String?,
    onFetchGitHubApk: (String) -> Unit,
    onAddEntry: (name: String, version: String, url: String, notes: String) -> Unit,
    onTogglePin: (ApkEntryEntity) -> Unit,
    onDeleteEntry: (ApkEntryEntity) -> Unit,
    onShowQr: (ApkEntryEntity) -> Unit,
    onAskEminiFindApk: (String) -> Unit
) {
    val context = LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    var quickUrl by remember { mutableStateOf("") }
    var githubRepo by remember { mutableStateOf("") }
    var searchApkQuery by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "apk_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("APK & QR Hub", style = MaterialTheme.typography.headlineMedium, color = InkPrimary)
                    Text(
                        "No login or sign-up — paste any APK release URL to get a direct link & scannable QR code",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_apk_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = LiquidCyan, contentColor = InkOnAccent)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        // Automated GitHub Releases APK Fetcher
        item(key = "github_release_card") {
            GlassCard(modifier = Modifier.fillMaxWidth(), highlighted = true) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = LiquidMint)
                        Text("GitHub Pre-Built APK", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    }
                    Text(
                        "Push this repo to GitHub and GitHub Actions automatically builds & publishes emini-latest.apk. Enter owner/repo below to fetch the direct download button and QR code (no login needed for public repos).",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    OutlinedTextField(
                        value = githubRepo,
                        onValueChange = { githubRepo = it },
                        label = { Text("owner/repository") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_repo_input")
                    )
                    Button(
                        onClick = { onFetchGitHubApk(githubRepo) },
                        enabled = githubRepo.isNotBlank() && !ghFetching,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fetch_github_apk_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = LiquidMint, contentColor = InkOnAccent)
                    ) {
                        if (ghFetching) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = InkOnAccent)
                        } else {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Fetch Latest Release APK")
                        }
                    }
                    ghStatus?.let { status ->
                        Text(status, style = MaterialTheme.typography.bodySmall, color = LiquidCyan)
                    }
                }
            }
        }

        // Instant URL -> QR generator card
        item(key = "instant_qr_generator") {
            GlassCard(modifier = Modifier.fillMaxWidth(), highlighted = true) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = LiquidCyan)
                        Text("Instant Download QR", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    }
                    Text(
                        "Paste any APK release URL (GitHub Releases, F-Droid, or your own server) to generate a scannable QR code & direct download action.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                    OutlinedTextField(
                        value = quickUrl,
                        onValueChange = { quickUrl = it },
                        label = { Text("https://example.com/app-release.apk") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_apk_url_field")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (quickUrl.isNotBlank()) {
                                    val normalized = if (quickUrl.startsWith("http://") || quickUrl.startsWith("https://")) {
                                        quickUrl.trim()
                                    } else "https://${quickUrl.trim()}"
                                    onShowQr(
                                        ApkEntryEntity(
                                            appName = "Download Link",
                                            version = "QR",
                                            downloadUrl = normalized
                                        )
                                    )
                                }
                            },
                            enabled = quickUrl.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("generate_qr_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = LiquidCyan, contentColor = InkOnAccent)
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Show QR")
                        }
                        OutlinedButton(
                            onClick = {
                                if (quickUrl.isNotBlank()) {
                                    val normalized = if (quickUrl.startsWith("http://") || quickUrl.startsWith("https://")) {
                                        quickUrl.trim()
                                    } else "https://${quickUrl.trim()}"
                                    openExternalLink(context, normalized)
                                }
                            },
                            enabled = quickUrl.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Open")
                        }
                    }
                }
            }
        }

        // Ask APinex web search for official APK download link
        item(key = "search_apk_card") {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = LiquidMint)
                        Text("Find Official APK Link", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchApkQuery,
                            onValueChange = { searchApkQuery = it },
                            placeholder = { Text("App name (e.g. VLC, Termux)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (searchApkQuery.isNotBlank()) {
                                    onAskEminiFindApk("Search official download link APK for ${searchApkQuery.trim()}")
                                    searchApkQuery = ""
                                }
                            },
                            enabled = searchApkQuery.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = LiquidMint, contentColor = InkOnAccent)
                        ) {
                            Text("Search")
                        }
                    }
                }
            }
        }

        if (entries.isEmpty()) {
            item(key = "empty_apk_state") {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.InstallMobile, contentDescription = null, tint = LiquidCyan, modifier = Modifier.size(36.dp))
                        Text("No saved APK links yet", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        Text(
                            "Tap Add to bookmark trusted app download links for one-tap browser access and instant QR sharing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                }
            }
        } else {
            items(entries, key = { it.id }) { entry ->
                GlassCard(modifier = Modifier.fillMaxWidth(), highlighted = entry.isPinned) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.appName, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    GlassPill {
                                        Text("v${entry.version}", style = MaterialTheme.typography.labelSmall, color = LiquidCyan)
                                    }
                                    if (entry.notes.isNotBlank()) {
                                        Text(entry.notes, style = MaterialTheme.typography.bodySmall, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            Row {
                                IconButton(onClick = { onTogglePin(entry) }) {
                                    Icon(
                                        Icons.Rounded.PushPin,
                                        contentDescription = "Pin entry",
                                        tint = if (entry.isPinned) LiquidCyan else InkMuted
                                    )
                                }
                                IconButton(onClick = { onDeleteEntry(entry) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete entry", tint = InkMuted)
                                }
                            }
                        }

                        Text(entry.downloadUrl, style = MaterialTheme.typography.labelSmall, color = InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = { openExternalLink(context, entry.downloadUrl) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = LiquidCyan, contentColor = InkOnAccent)
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Download")
                            }
                            OutlinedButton(
                                onClick = { onShowQr(entry) },
                                modifier = Modifier.weight(0.9f)
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("QR")
                            }
                            IconButton(onClick = { copyLink(context, entry.downloadUrl) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy link", tint = InkSecondary)
                            }
                            IconButton(onClick = { shareLink(context, entry.appName, entry.downloadUrl) }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share link", tint = InkSecondary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddApkDialog(
            onSave = { name, ver, url, notes ->
                onAddEntry(name, ver, url, notes)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
private fun AddApkDialog(
    onSave: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianElevated,
        title = { Text("Save APK Download Link", color = InkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("App Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = version, onValueChange = { version = it }, label = { Text("Version (e.g. 1.0)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Download URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(2.dp))
                Text(
                    "Downloads open safely via your system browser instead of silent dynamic execution.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, version, url, notes) },
                enabled = name.isNotBlank() && url.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = LiquidCyan, contentColor = InkOnAccent)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = InkSecondary) }
        }
    )
}
