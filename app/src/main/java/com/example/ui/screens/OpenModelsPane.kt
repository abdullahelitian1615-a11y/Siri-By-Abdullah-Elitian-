package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.LocalModelEntity
import com.example.data.hf.HfModelSummary
import com.example.data.hf.HfRepoFile
import com.example.data.hf.ModelFormatFilter
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkOnAccent
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LiquidAmber
import com.example.ui.theme.LiquidCoral
import com.example.ui.theme.LiquidCyan
import com.example.ui.theme.LiquidMint
import com.example.ui.theme.LiquidViolet
import com.example.ui.theme.ObsidianElevated
import java.util.Locale

@Composable
fun OpenModelsPane(
    searchQuery: String,
    selectedFilter: ModelFormatFilter,
    isSearching: Boolean,
    searchError: String?,
    results: List<HfModelSummary>,
    localModels: List<LocalModelEntity>,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (ModelFormatFilter) -> Unit,
    onTriggerSearch: () -> Unit,
    onInspectRepo: (HfModelSummary) -> Unit,
    onCancelDownload: (LocalModelEntity) -> Unit,
    onDeleteLocalModel: (LocalModelEntity) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Honest runtime & zero-login note
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = LiquidCyan, modifier = Modifier.size(18.dp))
                Text(
                    "Browse & download any public open-weight model from Hugging Face Hub with no login required. Files save directly to app storage. Running downloaded .gguf weights offline requires a native llama.cpp runtime app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
        }

        // Search box
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search Qwen, Gemma, Llama, Mistral, DeepSeek…") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hf_search_input")
                    )
                    Button(
                        onClick = onTriggerSearch,
                        enabled = !isSearching,
                        modifier = Modifier.testTag("hf_search_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = LiquidCyan, contentColor = InkOnAccent)
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = InkOnAccent)
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = "Search models")
                        }
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModelFormatFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { onSelectFilter(filter) },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LiquidCyan.copy(alpha = 0.25f),
                                selectedLabelColor = LiquidCyan
                            )
                        )
                    }
                }
            }
        }

        // Active & Downloaded Queue
        if (localModels.isNotEmpty()) {
            Text(
                "DOWNLOADED & QUEUE (${localModels.size})",
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted,
                modifier = Modifier.padding(start = 4.dp)
            )
            localModels.forEach { item ->
                LocalModelRow(
                    item = item,
                    onCancel = { onCancelDownload(item) },
                    onDelete = { onDeleteLocalModel(item) }
                )
            }
        }

        searchError?.let { err ->
            Text(err, style = MaterialTheme.typography.bodySmall, color = LiquidCoral, modifier = Modifier.padding(horizontal = 4.dp))
        }

        Text(
            if (results.isEmpty() && !isSearching) "TAP SEARCH TO BROWSE HUGGING FACE HUB"
            else "OPEN REPOSITORIES (${results.size})",
            style = MaterialTheme.typography.labelSmall,
            color = InkMuted,
            modifier = Modifier.padding(start = 4.dp)
        )

        results.forEach { model ->
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onInspectRepo(model) }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(model.name, style = MaterialTheme.typography.titleMedium, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(model.author, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                        }
                        OutlinedButton(onClick = { onInspectRepo(model) }) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Files")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassPill(accent = LiquidCyan, active = true) {
                            Text("${formatCount(model.downloads)} dl", style = MaterialTheme.typography.labelSmall, color = LiquidCyan)
                        }
                        GlassPill(accent = LiquidViolet, active = false) {
                            Text("${formatCount(model.likes)} ♥", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                        }
                        if (model.pipelineTag.isNotBlank()) {
                            GlassPill {
                                Text(model.pipelineTag, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalModelRow(
    item: LocalModelEntity,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = if (item.totalBytes > 0L) {
        (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        highlighted = item.status == "COMPLETED",
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.fileName.substringAfterLast('/'),
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(item.repoId, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                }
                if (item.status == "DOWNLOADING") {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Cancel, contentDescription = "Cancel download", tint = LiquidAmber)
                    }
                } else {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete model file", tint = InkSecondary)
                    }
                }
            }

            if (item.status == "DOWNLOADING") {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = LiquidCyan
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (icon, tint) = when (item.status) {
                    "COMPLETED" -> Icons.Rounded.CheckCircle to LiquidMint
                    "DOWNLOADING" -> Icons.Rounded.CloudDownload to LiquidCyan
                    else -> Icons.Rounded.ErrorOutline to LiquidCoral
                }
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                Text(
                    "${item.format} • ${formatBytes(item.downloadedBytes)}" +
                        if (item.totalBytes > 0) " / ${formatBytes(item.totalBytes)}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
            }
            item.errorMessage?.let { err ->
                Text(err, style = MaterialTheme.typography.labelSmall, color = LiquidCoral)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoFilesSheet(
    repo: HfModelSummary,
    files: List<HfRepoFile>,
    isLoading: Boolean,
    error: String?,
    onStartDownload: (HfRepoFile) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(repo.name, style = MaterialTheme.typography.titleLarge, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(repo.id, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = InkSecondary)
                }
            }

            when {
                isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = LiquidCyan)
                    }
                }
                error != null -> {
                    Text(error, style = MaterialTheme.typography.bodyMedium, color = LiquidCoral)
                }
                files.isEmpty() -> {
                    Text(
                        "No direct weight files (.gguf, .tflite, .onnx, .safetensors) found in this repo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary
                    )
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(files, key = { it.fileName }) { file ->
                            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            file.fileName.substringAfterLast('/'),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = InkPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${file.format} • ${if (file.sizeBytes > 0) formatBytes(file.sizeBytes) else "Unknown size"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkSecondary
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = { onStartDownload(file) },
                                        colors = ButtonDefaults.buttonColors(containerColor = LiquidCyan, contentColor = InkOnAccent)
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Get")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", kb)
    }
}

private fun formatCount(n: Long): String = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1_000.0)
    else -> n.toString()
}
