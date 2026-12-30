package com.example.services

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class EminiNotificationListenerService : NotificationListenerService() {

    companion object {
        @Volatile
        var instance: EminiNotificationListenerService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onListenerDisconnected() {
        if (instance === this) {
            instance = null
            _isConnected.value = false
        }
        super.onListenerDisconnected()
    }

    fun getActiveSummary(): String {
        val list: Array<StatusBarNotification> = activeNotifications ?: emptyArray()
        val readable = list.filter { !it.isOngoing }.take(6)
        if (readable.isEmpty()) return "You have no unread notifications right now."
        val items = readable.mapNotNull { sbn ->
            val extras = sbn.notification?.extras ?: return@mapNotNull null
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val piece = listOf(title, text).filter { it.isNotBlank() }.joinToString(": ")
            piece.ifBlank { null }
        }
        return if (items.isEmpty()) {
            "You have ${readable.size} active notifications."
        } else {
            "You have ${readable.size} notifications. " + items.joinToString(". ")
        }
    }

    fun dismissAll(): Int {
        val count = activeNotifications?.count { !it.isOngoing && it.isClearable } ?: 0
        runCatching { cancelAllNotifications() }
        return count
    }
}
