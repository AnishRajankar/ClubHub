package com.example.clubhub

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reads only WhatsApp notification payloads, and persists only exact group-title matches
 * from the user's local club watchlist. Android invokes notification callbacks on main;
 * SQLite work is moved to Dispatchers.IO.
 *
 * Every WhatsApp notification produces one entry in [CaptureLog] (and one metadata-only
 * "CLUBHUB_DIAG" Logcat line) that says why it was kept or ignored. Message text is never logged.
 */
class ClubNotificationListener : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var listenerConnected = false

    override fun onListenerConnected() {
        super.onListenerConnected()
        listenerConnected = true
        CaptureLog.setConnected(true)
        Log.i(DIAG, "listener_connected=true")
        InboxSignals.changed()
        catchUpOnActiveNotifications()
    }

    /**
     * When Android (re)connects this service (after a reboot, an update or a battery-saver kill),
     * WhatsApp notifications may already be sitting in the tray. Run them through the same
     * pipeline; the database fingerprint ignores anything already stored.
     */
    private fun catchUpOnActiveNotifications() {
        serviceScope.launch {
            val active = runCatching { activeNotifications }.getOrNull() ?: return@launch
            active.forEach { sbn ->
                if (sbn.packageName == WHATSAPP || sbn.packageName == WHATSAPP_BUSINESS) {
                    handlePosted(sbn, catchUp = true)
                }
            }
        }
    }

    override fun onListenerDisconnected() {
        listenerConnected = false
        CaptureLog.setConnected(false)
        Log.w(DIAG, "listener_connected=false; requesting rebind")
        requestRebind(ComponentName(this, ClubNotificationListener::class.java))
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        handlePosted(sbn, catchUp = false)
    }

    private fun handlePosted(sbn: StatusBarNotification, catchUp: Boolean) {
        val isWhatsApp = sbn.packageName == WHATSAPP || sbn.packageName == WHATSAPP_BUSINESS
        if (!catchUp) CaptureLog.noteSeen(isWhatsApp) // package names are counted, never stored
        if (!isWhatsApp) return

        val result = NotificationParser.parse(
            sbn = sbn,
            registeredGroups = Prefs.groups(applicationContext),
            acceptTitleOnly = Prefs.acceptTitleOnly(applicationContext)
        )
        if (result.messages.isEmpty()) {
            if (!catchUp) record(result, saved = null)
            return
        }

        val postedKey = sbn.key
        // Only notifications with positive group evidence may ever be dismissed.
        // Never dismiss during a catch-up pass: those notifications were already in the tray.
        val mayDismiss = result.verdict?.confidence == Confidence.HIGH && !catchUp
        serviceScope.launch {
            try {
                val saved = Store.get(applicationContext).saveCaptured(result.messages)
                record(result, saved = (if (saved) "saved" else "not_saved") + (if (catchUp) "_catchup" else ""))
                if (!saved) return@launch

                withContext(Dispatchers.Main.immediate) {
                    InboxSignals.changed()
                    // Dismiss only after durable local storage succeeded. Off by default.
                    // Do not attempt to cancel until Android has connected this listener.
                    if (mayDismiss && Prefs.autoDismiss(applicationContext) && listenerConnected) {
                        runCatching { cancelNotification(postedKey) }
                            .onFailure { Log.w(DIAG, "Could not dismiss captured notification", it) }
                    }
                }
            } catch (error: Exception) {
                record(result, saved = "save_error:${error.javaClass.simpleName}")
                Log.e(DIAG, "Could not save captured notification; leaving it in the tray", error)
            }
        }
    }

    private fun record(result: NotificationParser.Result, saved: String?) {
        val verdict = result.verdict
        val entry = CaptureLog.Entry(
            time = System.currentTimeMillis(),
            stage = result.stage,
            reason = verdict?.reason ?: "-",
            field = verdict?.field,
            confidence = verdict?.confidence?.name,
            groupFlag = result.groupFlag,
            hasMessagingStyle = result.signals?.hasMessagingStyle == true,
            titleFields = CaptureLog.describeTitleFields(result.signals),
            messageCount = result.messages.size,
            saved = saved,
            nearMiss = verdict?.nearMiss
        )
        CaptureLog.add(entry)
        // Metadata only: no titles, no senders, no message text.
        Log.i(
            DIAG,
            "whatsapp_posted stage=${entry.stage} reason=${entry.reason} field=${entry.field} " +
                "confidence=${entry.confidence} group_flag=${entry.groupFlag} " +
                "messaging_style=${entry.hasMessagingStyle} titles=[${entry.titleFields}] " +
                "messages=${entry.messageCount} saved=${entry.saved}"
        )
    }

    override fun onDestroy() {
        listenerConnected = false
        CaptureLog.setConnected(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val DIAG = "CLUBHUB_DIAG"
        private const val WHATSAPP = "com.whatsapp"
        private const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    }
}
