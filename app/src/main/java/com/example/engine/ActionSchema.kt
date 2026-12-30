package com.example.engine

import org.json.JSONArray
import org.json.JSONObject

enum class ActionType {
    SET_ALARM,
    SET_TIMER,
    SEND_MESSAGE,
    NAVIGATE,
    MEDIA_SCROLL,
    CLICK_TEXT,
    GLOBAL_ACTION,
    OPEN_APP,
    SEARCH_APP,
    OPEN_SETTINGS,
    DISMISS_NOTIFICATIONS,
    READ_NOTIFICATIONS,
    WEB_SEARCH,
    CROP_IMAGE,
    OPEN_APK_HUB,
    SPEAK_RESPONSE
}

enum class ActionStepStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FALLBACK,
    NEEDS_PERMISSION,
    FAILED
}

data class AssistantAction(
    val id: String,
    val type: ActionType,
    val label: String,
    val params: Map<String, String> = emptyMap(),
    val status: ActionStepStatus = ActionStepStatus.QUEUED,
    val statusDetail: String = ""
)

data class ParsedAssistantResponse(
    val replyText: String,
    val actions: List<AssistantAction>,
    val rawActionsJson: String? = null
)

object ActionSchema {
    const val SYSTEM_PROMPT = """
You are Emini, a liquid-glass voice & Android automation assistant powered by APinex AI.
Keep spoken/displayed answers concise, sharp, and genuinely helpful.
When the user asks to perform one or more device tasks, include a JSON block fenced with ```emini_actions ... ``` containing an array of structured actions:
Allowed action types and params:
- SET_ALARM: {"hour":"7","minute":"30","label":"Morning"}
- SET_TIMER: {"seconds":"300","label":"Tea"}
- SEND_MESSAGE: {"recipient":"Alex","body":"On my way"}
- NAVIGATE: {"destination":"Central Park"}
- MEDIA_SCROLL: {"direction":"DOWN|UP|LEFT|RIGHT","count":"2"}
- CLICK_TEXT: {"text":"Edit"}
- GLOBAL_ACTION: {"action":"BACK|HOME|RECENTS|NOTIFICATIONS|QUICK_SETTINGS|SCREENSHOT"}
- OPEN_APP: {"app":"YouTube"}
- SEARCH_APP: {"app":"YouTube","query":"lo-fi beats"}
- OPEN_SETTINGS: {"target":"airplane|wifi|bluetooth|display|sound|apps|accessibility|assistant"}
- DISMISS_NOTIFICATIONS: {}
- READ_NOTIFICATIONS: {}
- WEB_SEARCH: {"query":"latest news"}
- CROP_IMAGE: {}
- OPEN_APK_HUB: {}
- SPEAK_RESPONSE: {"text":"Done"}

Android OS honesty rules:
- Never claim Airplane Mode can be silently toggled by third-party apps; emit OPEN_SETTINGS with target="airplane".
- For photo editing/cropping, emit CROP_IMAGE so Emini opens the zero-permission photo picker & in-app crop studio.
- Never use UI Automator or Device Policy Manager references.
Always put normal human-readable reply text OUTSIDE the fenced ```emini_actions``` block.
"""

    fun parseModelResponse(raw: String): ParsedAssistantResponse {
        val regex = Regex("```(?:emini_actions|json)?\\s*(\\[.*?])\\s*```", RegexOption.DOT_MATCHES_ALL)
        val match = regex.find(raw)
        val jsonPart = match?.groupValues?.get(1)
        val cleanText = if (match != null) {
            raw.replace(match.value, "").trim().ifBlank { "Working on it." }
        } else {
            raw.trim()
        }

        val actions = if (jsonPart != null) parseJsonArray(jsonPart) else emptyList()
        return ParsedAssistantResponse(cleanText, actions, jsonPart)
    }

    private fun parseJsonArray(jsonStr: String): List<AssistantAction> {
        return runCatching {
            val arr = JSONArray(jsonStr)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val typeStr = obj.optString("type").uppercase()
                    val type = runCatching { ActionType.valueOf(typeStr) }.getOrNull() ?: continue
                    val paramsObj = obj.optJSONObject("params") ?: obj
                    val params = mutableMapOf<String, String>()
                    val keys = paramsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k != "type" && k != "label_ui" && k != "params") {
                            params[k] = paramsObj.optString(k)
                        }
                    }
                    val label = obj.optString("description")
                        .ifBlank { buildLabel(type, params) }
                    add(
                        AssistantAction(
                            id = "${System.currentTimeMillis()}_$i",
                            type = type,
                            label = label,
                            params = params
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /** Local deterministic fast-path parser so OS intents work even offline or before API key setup. */
    fun parseLocalFastActions(command: String): List<AssistantAction> {
        val lower = command.trim().lowercase()
        val list = mutableListOf<AssistantAction>()
        val idBase = System.currentTimeMillis()

        if (lower.contains("airplane mode") || lower.contains("flight mode")) {
            list += AssistantAction("${idBase}_ap", ActionType.OPEN_SETTINGS, "Open Airplane Mode settings", mapOf("target" to "airplane"))
        }
        if (lower.contains("wifi settings") || lower.contains("wi-fi settings") || lower == "open wifi") {
            list += AssistantAction("${idBase}_wf", ActionType.OPEN_SETTINGS, "Open Wi-Fi panel", mapOf("target" to "wifi"))
        }
        if (lower.contains("bluetooth")) {
            list += AssistantAction("${idBase}_bt", ActionType.OPEN_SETTINGS, "Open Bluetooth settings", mapOf("target" to "bluetooth"))
        }
        if (lower.contains("crop") || lower.contains("edit my photo") || lower.contains("edit photo")) {
            list += AssistantAction("${idBase}_crop", ActionType.CROP_IMAGE, "Open Photo Crop Studio")
        }
        if (lower.contains("open apk") || lower.contains("apk button") || lower.contains("apk hub") || lower.contains("sideload")) {
            list += AssistantAction("${idBase}_apk", ActionType.OPEN_APK_HUB, "Open APK & QR Hub")
        }
        if (lower.contains("dismiss notification") || lower.contains("clear notification")) {
            list += AssistantAction("${idBase}_dn", ActionType.DISMISS_NOTIFICATIONS, "Dismiss notifications")
        }
        if (lower.contains("read notification") || lower.contains("what notification") || lower.contains("check notification")) {
            list += AssistantAction("${idBase}_rn", ActionType.READ_NOTIFICATIONS, "Read active notifications")
        }
        if (lower.contains("scroll down") || lower.contains("next reel") || lower.contains("next short")) {
            val count = Regex("(\\d+)").find(lower)?.groupValues?.get(1) ?: "1"
            list += AssistantAction("${idBase}_sd", ActionType.MEDIA_SCROLL, "Scroll down ×$count", mapOf("direction" to "DOWN", "count" to count))
        } else if (lower.contains("scroll up") || lower.contains("previous reel") || lower.contains("previous short")) {
            val count = Regex("(\\d+)").find(lower)?.groupValues?.get(1) ?: "1"
            list += AssistantAction("${idBase}_su", ActionType.MEDIA_SCROLL, "Scroll up ×$count", mapOf("direction" to "UP", "count" to count))
        }

        val alarmMatch = Regex("(?:set\\s+)?alarm\\s+(?:for\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(lower)
        if (alarmMatch != null) {
            var hour = alarmMatch.groupValues[1].toIntOrNull() ?: 7
            val minute = alarmMatch.groupValues[2].toIntOrNull() ?: 0
            val ampm = alarmMatch.groupValues[3]
            if (ampm == "pm" && hour in 1..11) hour += 12
            if (ampm == "am" && hour == 12) hour = 0
            list += AssistantAction(
                "${idBase}_al",
                ActionType.SET_ALARM,
                "Set alarm for %02d:%02d".format(hour, minute),
                mapOf("hour" to hour.toString(), "minute" to minute.toString(), "label" to "Emini Alarm")
            )
        }

        val timerMatch = Regex("(?:set\\s+)?timer\\s+(?:for\\s+)?(\\d+)\\s*(second|sec|minute|min|hour|hr)s?").find(lower)
        if (timerMatch != null) {
            val qty = timerMatch.groupValues[1].toIntOrNull() ?: 1
            val unit = timerMatch.groupValues[2]
            val secs = when {
                unit.startsWith("hour") || unit.startsWith("hr") -> qty * 3600
                unit.startsWith("min") -> qty * 60
                else -> qty
            }
            list += AssistantAction(
                "${idBase}_tm",
                ActionType.SET_TIMER,
                "Set timer for $qty $unit",
                mapOf("seconds" to secs.toString(), "label" to "Emini Timer")
            )
        }

        val navMatch = Regex("(?:navigate|route|directions?)\\s+(?:to|for)\\s+(.+)").find(lower)
        if (navMatch != null) {
            val dest = navMatch.groupValues[1].trim()
            list += AssistantAction("${idBase}_nav", ActionType.NAVIGATE, "Navigate to $dest", mapOf("destination" to dest))
        }

        val openMatch = Regex("^(?:open|launch|go to)\\s+([a-z0-9\\s]+)$").find(lower)
        if (openMatch != null && list.isEmpty()) {
            val appName = openMatch.groupValues[1].trim()
            if (appName !in listOf("settings", "apk", "apk hub", "photo editor")) {
                list += AssistantAction("${idBase}_op", ActionType.OPEN_APP, "Open $appName", mapOf("app" to appName))
            } else if (appName == "settings") {
                list += AssistantAction("${idBase}_set", ActionType.OPEN_SETTINGS, "Open Settings", mapOf("target" to "main"))
            }
        }

        return list
    }

    private fun buildLabel(type: ActionType, params: Map<String, String>): String = when (type) {
        ActionType.SET_ALARM -> "Set alarm ${params["hour"] ?: "7"}:${(params["minute"] ?: "0").padStart(2, '0')}"
        ActionType.SET_TIMER -> "Set timer (${params["seconds"] ?: "60"}s)"
        ActionType.SEND_MESSAGE -> "Draft message to ${params["recipient"] ?: "contact"}"
        ActionType.NAVIGATE -> "Navigate to ${params["destination"] ?: "destination"}"
        ActionType.MEDIA_SCROLL -> "Scroll ${params["direction"] ?: "DOWN"} ×${params["count"] ?: "1"}"
        ActionType.CLICK_TEXT -> "Tap \"${params["text"] ?: "item"}\""
        ActionType.GLOBAL_ACTION -> "System action: ${params["action"] ?: "BACK"}"
        ActionType.OPEN_APP -> "Open ${params["app"] ?: "app"}"
        ActionType.SEARCH_APP -> "Search ${params["app"] ?: "app"} for \"${params["query"] ?: ""}\""
        ActionType.OPEN_SETTINGS -> "Open ${params["target"] ?: "system"} settings"
        ActionType.DISMISS_NOTIFICATIONS -> "Dismiss notifications"
        ActionType.READ_NOTIFICATIONS -> "Read notifications"
        ActionType.WEB_SEARCH -> "Web search: ${params["query"] ?: ""}"
        ActionType.CROP_IMAGE -> "Open Photo Crop Studio"
        ActionType.OPEN_APK_HUB -> "Open APK & QR Hub"
        ActionType.SPEAK_RESPONSE -> "Speak response"
    }
}
