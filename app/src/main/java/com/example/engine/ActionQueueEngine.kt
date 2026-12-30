package com.example.engine

import android.accessibilityservice.AccessibilityService
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import com.example.data.db.ActionLogDao
import com.example.data.db.ActionLogEntity
import com.example.services.EminiAccessibilityService
import com.example.services.EminiNotificationListenerService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ExecutionCallbacks(
    val onOpenPhotoEditor: () -> Unit,
    val onOpenApkHub: () -> Unit,
    val onSpeak: (String) -> Unit,
    val onOpenPermissions: () -> Unit
)

class ActionQueueEngine(
    private val context: Context,
    private val actionLogDao: ActionLogDao
) {
    private val mutableQueue = MutableStateFlow<List<AssistantAction>>(emptyList())
    val queue: StateFlow<List<AssistantAction>> = mutableQueue.asStateFlow()

    suspend fun enqueueAndExecute(
        commandText: String,
        modelUsed: String?,
        actions: List<AssistantAction>,
        callbacks: ExecutionCallbacks
    ) {
        if (actions.isEmpty()) return
        mutableQueue.value = actions.map {
            it.copy(status = ActionStepStatus.QUEUED, statusDetail = "Pending")
        }

        actions.forEachIndexed { idx, step ->
            setStatus(idx, ActionStepStatus.RUNNING, "Executing…")
            val outcome = runStep(step, callbacks)
            setStatus(idx, outcome.first, outcome.second)
            actionLogDao.insert(
                ActionLogEntity(
                    commandText = commandText,
                    actionType = step.type.name,
                    summary = "${step.label}: ${outcome.second}",
                    status = outcome.first.name,
                    modelUsed = modelUsed
                )
            )
            delay(180)
        }
    }

    fun clearQueue() {
        mutableQueue.value = emptyList()
    }

    private fun setStatus(idx: Int, state: ActionStepStatus, info: String) {
        mutableQueue.value = mutableQueue.value.mapIndexed { i, entry ->
            if (i == idx) entry.copy(status = state, statusDetail = info) else entry
        }
    }

    private suspend fun runStep(
        step: AssistantAction,
        cb: ExecutionCallbacks
    ): Pair<ActionStepStatus, String> = runCatching {
        when (step.type) {
            ActionType.SET_ALARM -> dispatchAlarm(step.params)
            ActionType.SET_TIMER -> dispatchTimer(step.params)
            ActionType.SEND_MESSAGE -> dispatchMessageDraft(step.params)
            ActionType.NAVIGATE -> dispatchMapRoute(step.params)
            ActionType.MEDIA_SCROLL -> dispatchScrollGesture(step.params)
            ActionType.CLICK_TEXT -> dispatchNodeTap(step.params)
            ActionType.GLOBAL_ACTION -> dispatchGlobalKey(step.params)
            ActionType.OPEN_APP -> dispatchAppLaunch(step.params)
            ActionType.SEARCH_APP -> dispatchSearchQuery(step.params)
            ActionType.OPEN_SETTINGS -> dispatchSystemPanel(step.params)
            ActionType.DISMISS_NOTIFICATIONS -> clearDeviceNotifications()
            ActionType.READ_NOTIFICATIONS -> readDeviceNotifications(cb)
            ActionType.WEB_SEARCH -> launchBrowserSearch(step.params["query"].orEmpty())
            ActionType.CROP_IMAGE -> {
                cb.onOpenPhotoEditor()
                ActionStepStatus.COMPLETED to "Photo Studio opened"
            }
            ActionType.OPEN_APK_HUB -> {
                cb.onOpenApkHub()
                ActionStepStatus.COMPLETED to "APK Hub opened"
            }
            ActionType.SPEAK_RESPONSE -> {
                cb.onSpeak(step.params["text"].orEmpty())
                ActionStepStatus.COMPLETED to "Spoken aloud"
            }
        }
    }.getOrElse { err ->
        ActionStepStatus.FAILED to (err.localizedMessage ?: "Execution error")
    }

    private fun dispatchAlarm(p: Map<String, String>): Pair<ActionStepStatus, String> {
        val h = (p["hour"]?.toIntOrNull() ?: 7).coerceIn(0, 23)
        val m = (p["minute"]?.toIntOrNull() ?: 0).coerceIn(0, 59)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h)
            .putExtra(AlarmClock.EXTRA_MINUTES, m)
            .putExtra(AlarmClock.EXTRA_MESSAGE, p["label"] ?: "Emini")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIfHandled(intent, "Alarm ready for %02d:%02d".format(h, m))
    }

    private fun dispatchTimer(p: Map<String, String>): Pair<ActionStepStatus, String> {
        val s = (p["seconds"]?.toIntOrNull() ?: 60).coerceAtLeast(1)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, s)
            .putExtra(AlarmClock.EXTRA_MESSAGE, p["label"] ?: "Emini")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIfHandled(intent, "Timer ready (${s}s)")
    }

    private fun dispatchMessageDraft(p: Map<String, String>): Pair<ActionStepStatus, String> {
        val target = p["recipient"].orEmpty()
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(target)}"))
            .putExtra("sms_body", p["body"].orEmpty())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIfHandled(intent, "Draft opened for confirmation")
    }

    private fun dispatchMapRoute(p: Map<String, String>): Pair<ActionStepStatus, String> {
        val place = p["destination"].orEmpty()
        val navIntent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(place)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (navIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(navIntent)
            return ActionStepStatus.COMPLETED to "Routing to $place"
        }
        val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(place)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIfHandled(geoIntent, "Opened map coordinates for $place", fallback = true)
    }

    private suspend fun dispatchScrollGesture(p: Map<String, String>): Pair<ActionStepStatus, String> {
        val svc = EminiAccessibilityService.instance
            ?: return ActionStepStatus.NEEDS_PERMISSION to "Turn on Accessibility for scrolling"
        val direction = p["direction"]?.uppercase() ?: "DOWN"
        val repeats = (p["count"]?.toIntOrNull() ?: 1).coerceIn(1, 5)
        var done = 0
        repeat(repeats) {
            if (svc.performScroll(direction)) done++
            delay(400)
        }
        return if (done > 0) ActionStepStatus.COMPLETED to "Scrolled $direction ($done×)"
        else ActionStepStatus.FAILED to "Scroll gesture rejected"
    }

    private fun dispatchNodeTap(p: Map<String, String>): Pair<ActionStepStatus, String> {
        val svc = EminiAccessibilityService.instance
            ?: return ActionStepStatus.NEEDS_PERMISSION to "Turn on Accessibility to tap controls"
        val label = p["text"].orEmpty()
        return if (svc.clickNodeByText(label)) ActionStepStatus.COMPLETED to "Tapped $label"
        else ActionStepStatus.FAILED to "Element \"$label\" not visible"
    }

    private fun dispatchGlobalKey(p: Map<String, String>): Pair<ActionStepStatus, String> {
        val svc = EminiAccessibilityService.instance
            ?: return ActionStepStatus.NEEDS_PERMISSION to "Turn on Accessibility for navigation keys"
        val key = p["action"]?.uppercase() ?: "BACK"
        val code = when (key) {
            "HOME" -> AccessibilityService.GLOBAL_ACTION_HOME
            "RECENTS" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            "NOTIFICATIONS" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            "QUICK_SETTINGS" -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            "SCREENSHOT" -> if (Build.VERSION.SDK_INT >= 28) AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT else AccessibilityService.GLOBAL_ACTION_HOME
            else -> AccessibilityService.GLOBAL_ACTION_BACK
        }
        return if (svc.performGlobalAction(code)) ActionStepStatus.COMPLETED to "Sent $key"
        else ActionStepStatus.FAILED to "System blocked $key"
    }

    private fun dispatchAppLaunch(p: Map<String, String>): Pair<ActionStepStatus, String> {
        val name = p["app"].orEmpty().trim()
        val pkg = lookupPackage(name)
            ?: return ActionStepStatus.FALLBACK to "Could not find \"$name\" among installed apps"
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return ActionStepStatus.FAILED to "App has no launcher entry"
        context.startActivity(intent)
        return ActionStepStatus.COMPLETED to "Opened $name"
    }

    private fun dispatchSearchQuery(p: Map<String, String>): Pair<ActionStepStatus, String> {
        val app = p["app"].orEmpty()
        val q = p["query"].orEmpty()
        val combined = if (app.isNotBlank()) "$app $q" else q
        val intent = Intent(Intent.ACTION_WEB_SEARCH)
            .putExtra(SearchManager.QUERY, combined)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIfHandled(intent, "Searched \"$combined\"")
    }

    private fun dispatchSystemPanel(p: Map<String, String>): Pair<ActionStepStatus, String> {
        val target = p["target"]?.lowercase() ?: "main"
        val intent = when (target) {
            "airplane", "flight" -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            "wifi", "wi-fi" -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS)
            "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "display" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "sound", "volume" -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_VOLUME) else Intent(Settings.ACTION_SOUND_SETTINGS)
            "apps" -> Intent(Settings.ACTION_APPLICATION_SETTINGS)
            "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "assistant" -> Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
            else -> Intent(Settings.ACTION_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return if (target == "airplane" || target == "flight") {
            ActionStepStatus.FALLBACK to "Opened Airplane settings (direct toggle restricted by Android)"
        } else {
            ActionStepStatus.COMPLETED to "Opened $target settings"
        }
    }

    private fun clearDeviceNotifications(): Pair<ActionStepStatus, String> {
        val listener = EminiNotificationListenerService.instance
            ?: return ActionStepStatus.NEEDS_PERMISSION to "Enable Notification Access first"
        val cleared = listener.dismissAll()
        return ActionStepStatus.COMPLETED to "Cleared $cleared notification(s)"
    }

    private fun readDeviceNotifications(cb: ExecutionCallbacks): Pair<ActionStepStatus, String> {
        val listener = EminiNotificationListenerService.instance
            ?: return ActionStepStatus.NEEDS_PERMISSION to "Enable Notification Access first"
        val text = listener.getActiveSummary()
        cb.onSpeak(text)
        return ActionStepStatus.COMPLETED to text
    }

    private fun launchBrowserSearch(query: String): Pair<ActionStepStatus, String> {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=${Uri.encode(query)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIfHandled(intent, "Opened web results")
    }

    private fun launchIfHandled(
        intent: Intent,
        msg: String,
        fallback: Boolean = false
    ): Pair<ActionStepStatus, String> {
        return if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            (if (fallback) ActionStepStatus.FALLBACK else ActionStepStatus.COMPLETED) to msg
        } else {
            ActionStepStatus.FAILED to "No matching handler app installed"
        }
    }

    fun getInstalledApps(): List<Pair<String, String>> {
        val pm = context.packageManager
        val filter = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(filter, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
    }

    private fun lookupPackage(query: String): String? {
        if (query.isBlank()) return null
        val apps = getInstalledApps()
        return apps.find { it.first.equals(query, ignoreCase = true) }?.second
            ?: apps.find {
                it.first.contains(query, ignoreCase = true) ||
                    it.second.contains(query, ignoreCase = true)
            }?.second
    }
}
