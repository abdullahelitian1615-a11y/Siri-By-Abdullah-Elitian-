package com.example.data.prefs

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

private val Context.eminiDataStore: DataStore<Preferences> by preferencesDataStore(name = "emini_prefs")

data class EminiSettings(
    val autoSwitchEnabled: Boolean = true,
    val selectedModelId: String = "free/qwen4-35B-A3B",
    val failoverTimeoutMs: Int = 3500, // fast hedging / failover timeout
    val speakRepliesEnabled: Boolean = true,
    val overlayWakeEnabled: Boolean = false,
    val continuousWakeEnabled: Boolean = false,
    val allowWithoutEminiWord: Boolean = true,
    val pauseWakeOnScreenOff: Boolean = true,
    val pauseWakeOnBatterySaver: Boolean = true,
    val webSearchAutoEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val accessibilityDisclosureAccepted: Boolean = false,
    val notificationDisclosureAccepted: Boolean = false
)

class EminiPreferences(private val context: Context) {
    private object Keys {
        val AUTO_SWITCH = booleanPreferencesKey("auto_switch")
        val SELECTED_MODEL = stringPreferencesKey("selected_model")
        val FAILOVER_TIMEOUT_MS = intPreferencesKey("failover_timeout_ms")
        val SPEAK_REPLIES = booleanPreferencesKey("speak_replies")
        val OVERLAY_WAKE = booleanPreferencesKey("overlay_wake")
        val CONTINUOUS_WAKE = booleanPreferencesKey("continuous_wake")
        val ALLOW_WITHOUT_EMINI = booleanPreferencesKey("allow_without_emini")
        val PAUSE_WAKE_SCREEN_OFF = booleanPreferencesKey("pause_wake_screen_off")
        val PAUSE_WAKE_BATTERY_SAVER = booleanPreferencesKey("pause_wake_battery_saver")
        val WEB_SEARCH_AUTO = booleanPreferencesKey("web_search_auto")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val ACCESSIBILITY_DISCLOSED = booleanPreferencesKey("accessibility_disclosed")
        val NOTIFICATION_DISCLOSED = booleanPreferencesKey("notification_disclosed")
    }

    val settingsFlow: Flow<EminiSettings> = context.eminiDataStore.data.map { prefs ->
        EminiSettings(
            autoSwitchEnabled = prefs[Keys.AUTO_SWITCH] ?: true,
            selectedModelId = prefs[Keys.SELECTED_MODEL] ?: "free/qwen4-35B-A3B",
            failoverTimeoutMs = prefs[Keys.FAILOVER_TIMEOUT_MS] ?: 3500,
            speakRepliesEnabled = prefs[Keys.SPEAK_REPLIES] ?: true,
            overlayWakeEnabled = prefs[Keys.OVERLAY_WAKE] ?: false,
            continuousWakeEnabled = prefs[Keys.CONTINUOUS_WAKE] ?: false,
            allowWithoutEminiWord = prefs[Keys.ALLOW_WITHOUT_EMINI] ?: true,
            pauseWakeOnScreenOff = prefs[Keys.PAUSE_WAKE_SCREEN_OFF] ?: true,
            pauseWakeOnBatterySaver = prefs[Keys.PAUSE_WAKE_BATTERY_SAVER] ?: true,
            webSearchAutoEnabled = prefs[Keys.WEB_SEARCH_AUTO] ?: true,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            accessibilityDisclosureAccepted = prefs[Keys.ACCESSIBILITY_DISCLOSED] ?: false,
            notificationDisclosureAccepted = prefs[Keys.NOTIFICATION_DISCLOSED] ?: false
        )
    }

    suspend fun setAutoSwitch(enabled: Boolean) {
        context.eminiDataStore.edit { it[Keys.AUTO_SWITCH] = enabled }
    }

    suspend fun setSelectedModel(modelId: String) {
        context.eminiDataStore.edit { it[Keys.SELECTED_MODEL] = modelId }
    }

    suspend fun setFailoverTimeoutMs(timeoutMs: Int) {
        context.eminiDataStore.edit { it[Keys.FAILOVER_TIMEOUT_MS] = timeoutMs }
    }

    suspend fun setSpeakReplies(enabled: Boolean) {
        context.eminiDataStore.edit { it[Keys.SPEAK_REPLIES] = enabled }
    }

    suspend fun setOverlayWake(enabled: Boolean) {
        context.eminiDataStore.edit { it[Keys.OVERLAY_WAKE] = enabled }
    }

    suspend fun setContinuousWake(enabled: Boolean) {
        context.eminiDataStore.edit { it[Keys.CONTINUOUS_WAKE] = enabled }
    }

    suspend fun setAllowWithoutEmini(enabled: Boolean) {
        context.eminiDataStore.edit { it[Keys.ALLOW_WITHOUT_EMINI] = enabled }
    }

    suspend fun setPauseWakeOnScreenOff(enabled: Boolean) {
        context.eminiDataStore.edit { it[Keys.PAUSE_WAKE_SCREEN_OFF] = enabled }
    }

    suspend fun setPauseWakeOnBatterySaver(enabled: Boolean) {
        context.eminiDataStore.edit { it[Keys.PAUSE_WAKE_BATTERY_SAVER] = enabled }
    }

    suspend fun setWebSearchAuto(enabled: Boolean) {
        context.eminiDataStore.edit { it[Keys.WEB_SEARCH_AUTO] = enabled }
    }

    suspend fun setAccessibilityDisclosureAccepted(accepted: Boolean) {
        context.eminiDataStore.edit { it[Keys.ACCESSIBILITY_DISCLOSED] = accepted }
    }

    suspend fun setNotificationDisclosureAccepted(accepted: Boolean) {
        context.eminiDataStore.edit { it[Keys.NOTIFICATION_DISCLOSED] = accepted }
    }
}
