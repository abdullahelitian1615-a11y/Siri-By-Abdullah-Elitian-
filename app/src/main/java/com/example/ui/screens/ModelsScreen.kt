package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.apinex.ApinexModelSpec
import com.example.data.apinex.ModelHealthSnapshot
import com.example.data.db.LocalModelEntity
import com.example.data.hf.HfModelSummary
import com.example.data.hf.ModelFormatFilter
import com.example.data.prefs.EminiSettings
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LiquidAmber
import com.example.ui.theme.LiquidCoral
import com.example.ui.theme.LiquidCyan
import com.example.ui.theme.LiquidMint
import com.example.ui.theme.LiquidViolet

@Composable
fun ModelsScreen(
    settings: EminiSettings,
    models: List<ApinexModelSpec>,
    healthMap: Map<String, ModelHealthSnapshot>,
    isSyncing: Boolean,
    hasImageGen: Boolean,
    hasVideoGen: Boolean,
    apiKeyConfigured: Boolean,
    hfQuery: String,
    hfFilter: ModelFormatFilter,
    hfSearching: Boolean,
    hfError: String?,
    hfResults: List<HfModelSummary>,
    localModels: List<LocalModelEntity>,
    onToggleAutoSwitch: (Boolean) -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectTimeoutMs: (Int) -> Unit,
    onSyncLiveModels: () -> Unit,
    onResetHealth: () -> Unit,
    onHfQueryChange: (String) -> Unit,
    onHfFilterSelect: (ModelFormatFilter) -> Unit,
    onHfSearch: () -> Unit,
    onInspectHfRepo: (HfModelSummary) -> Unit,
    onCancelDownload: (LocalModelEntity) -> Unit,
    onDeleteLocalModel: (LocalModelEntity) -> Unit
) {
    var modeTab by remember { mutableIntStateOf(0) } // 0 = APinex Cloud, 1 = Open Downloads

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            if (modeTab == 0) "APinex Router" else "Model Library",
                            style = MaterialTheme.typography.headlineMedium,
                            color = InkPrimary
                        )
                        Text(
                            if (modeTab == 0) "https://api.apinex.bond/v1 • ${models.size} models"
                            else "Open-weight downloads • No login required",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary
                        )
                    }
                    if (modeTab == 0) {
                        Row {
                            IconButton(onClick = onResetHealth) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset model health", tint = InkSecondary)
                            }
                            IconButton(
                                onClick = onSyncLiveModels,
                                enabled = !isSyncing,
                                modifier = Modifier.testTag("sync_models_button")
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = LiquidCyan)
                                } else {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Sync live models", tint = LiquidCyan)
                                }
                            }
                        }
                    }
                }

                // Segmented switcher between Cloud Router and Open-Weight Hub Downloads
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = modeTab == 0,
                        onClick = { modeTab = 0 },
                        leadingIcon = { Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("APinex Cloud") },
                        modifier = Modifier.testTag("models_tab_cloud"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LiquidCyan.copy(alpha = 0.25f),
                            selectedLabelColor = LiquidCyan,
                            selectedLeadingIconColor = LiquidCyan
                        )
                    )
                    FilterChip(
                        selected = modeTab == 1,
                        onClick = {
                            modeTab = 1
                            if (hfResults.isEmpty() && !hfSearching) onHfSearch()
                        },
                        leadingIcon = { Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Open Downloads") },
                        modifier = Modifier.testTag("models_tab_downloads"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LiquidCyan.copy(alpha = 0.25f),
                            selectedLabelColor = LiquidCyan,
                            selectedLeadingIconColor = LiquidCyan
                        )
                    )
                }
            }
        }

        if (modeTab == 1) {
            item(key = "open_models_pane") {
                OpenModelsPane(
                    searchQuery = hfQuery,
                    selectedFilter = hfFilter,
                    isSearching = hfSearching,
                    searchError = hfError,
                    results = hfResults,
                    localModels = localModels,
                    onSearchQueryChange = onHfQueryChange,
                    onSelectFilter = onHfFilterSelect,
                    onTriggerSearch = onHfSearch,
                    onInspectRepo = onInspectHfRepo,
                    onCancelDownload = onCancelDownload,
                    onDeleteLocalModel = onDeleteLocalModel
                )
            }
        } else {
            item(key = "auto_switch_card") {
                GlassCard(modifier = Modifier.fillMaxWidth(), highlighted = settings.autoSwitchEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = LiquidCyan)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("Intelligent Auto-Switch", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                    Text(
                                        "Sub-10ms circuit breaker ranks latency, quality & task profile automatically.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary
                                    )
                                }
                            }
                            Switch(
                                checked = settings.autoSwitchEnabled,
                                onCheckedChange = onToggleAutoSwitch,
                                modifier = Modifier.testTag("auto_switch_toggle"),
                                colors = SwitchDefaults.colors(checkedThumbColor = LiquidCyan, checkedTrackColor = LiquidCyan.copy(alpha = 0.35f))
                            )
                        }

                        Text("FAILOVER TIMEOUT", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1500 to "1.5s Turbo", 3500 to "3.5s Fast", 10000 to "10s Safe").forEach { (ms, label) ->
                                FilterChip(
                                    selected = settings.failoverTimeoutMs == ms,
                                    onClick = { onSelectTimeoutMs(ms) },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LiquidCyan.copy(alpha = 0.25f),
                                        selectedLabelColor = LiquidCyan
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassPill(accent = if (apiKeyConfigured) LiquidMint else LiquidAmber, active = true) {
                                Text(
                                    if (apiKeyConfigured) "Key Ready" else "Secret Needed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (apiKeyConfigured) LiquidMint else LiquidAmber
                                )
                            }
                            if (hasImageGen) {
                                GlassPill(accent = LiquidViolet, active = true) {
                                    Text("Image Gen Active", style = MaterialTheme.typography.labelSmall, color = LiquidViolet)
                                }
                            }
                            if (hasVideoGen) {
                                GlassPill(accent = LiquidCyan, active = true) {
                                    Text("Video Gen Active", style = MaterialTheme.typography.labelSmall, color = LiquidCyan)
                                }
                            }
                        }
                        if (!hasImageGen && !hasVideoGen) {
                            Text(
                                "Image & video generation controls stay hidden until a synced APinex model advertises those capabilities.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted
                            )
                        }
                    }
                }
            }

            items(models, key = { it.id }) { spec ->
                val health = healthMap[spec.id] ?: ModelHealthSnapshot(spec.id)
                val isSelected = settings.selectedModelId == spec.id
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    highlighted = isSelected && !settings.autoSwitchEnabled,
                    onClick = { onSelectModel(spec.id) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(spec.displayName, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                                    if (isSelected) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = LiquidCyan, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(spec.id, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            }
                            GlassPill(
                                accent = when {
                                    health.isCoolingDown -> LiquidCoral
                                    health.healthScore >= 85 -> LiquidMint
                                    else -> LiquidAmber
                                },
                                active = true
                            ) {
                                Text(
                                    text = if (health.isCoolingDown) "Cooling" else "${health.healthScore}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (health.isCoolingDown) LiquidCoral else InkPrimary
                                )
                            }
                        }

                        Text(spec.description, style = MaterialTheme.typography.bodySmall, color = InkSecondary)

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassPill {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = LiquidCyan, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = if (health.avgLatencyMs > 0) "${health.avgLatencyMs}ms" else "Fast ${spec.speedRank}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary
                                    )
                                }
                            }
                            GlassPill {
                                Text(spec.providerTag, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                            }
                            if (spec.supportsVision) {
                                GlassPill(accent = LiquidViolet, active = true) {
                                    Text("Vision", style = MaterialTheme.typography.labelSmall, color = LiquidViolet)
                                }
                            }
                            if (health.successCount > 0 || health.failureCount > 0) {
                                Text(
                                    "${health.successCount} ok / ${health.failureCount} err",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted
                                )
                            }
                        }

                        health.lastError?.let { err ->
                            Text(err, style = MaterialTheme.typography.labelSmall, color = LiquidCoral)
                        }
                    }
                }
            }
        }
    }
}
