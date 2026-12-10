package com.example.clubhub

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shows, on the phone itself, whether the listener is connected, whether WhatsApp notifications
 * are arriving, and why each one was captured or ignored. No message text is shown or stored.
 */
@Composable
fun CaptureDiagnosticsCard() {
    val context = LocalContext.current
    val revision = CaptureLog.revision // re-read whenever a new decision is logged
    val entries = remember(revision) { CaptureLog.snapshot() }
    val groupCount = remember(revision) { Prefs.groups(context).size }
    val connected = CaptureLog.listenerConnected
    val stats = CaptureLog.stats
    var titleOnly by remember { mutableStateOf(Prefs.acceptTitleOnly(context)) }
    var reconnectNote by remember { mutableStateOf<String?>(null) }

    Card(shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Capture diagnostics",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                if (connected) "Listener: connected to Android"
                else "Listener: NOT connected. Android is not delivering notifications to ClubHub.",
                fontWeight = FontWeight.Medium
            )

            val lastSeen = if (stats.lastWhatsAppAt > 0L) ", last WhatsApp one at ${formatClock(stats.lastWhatsAppAt)}" else ""
            Text(
                "Notifications seen since ClubHub started: ${stats.total} (from WhatsApp: ${stats.whatsApp}$lastSeen)",
                style = MaterialTheme.typography.bodySmall
            )

            if (!connected) {
                Text(
                    "If Notification access is ON but this still says not connected, tap Reconnect. If that fails, switch ClubHub's notification access off and on again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (stats.whatsApp == 0) {
                Text(
                    "Connected, but no WhatsApp notification has reached ClubHub yet. Send a fresh message to a group that is not muted. If WhatsApp runs in Dual Messenger or Secure Folder, ClubHub cannot see it there.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val batteryExempt = remember(revision) {
                runCatching {
                    (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                        .isIgnoringBatteryOptimizations(context.packageName)
                }.getOrDefault(false)
            }
            Text(
                if (batteryExempt) "Background running: ClubHub is exempt from battery optimisation (good)."
                else "Background running: battery optimisation is ON for ClubHub, so Android may stop it while the phone is idle.",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            if (!batteryExempt) {
                Text(
                    "Tap the button, find ClubHub, choose Don't optimise. On Samsung also open Settings > Battery > Background usage limits > Never auto sleeping apps and add ClubHub. Do not Force stop ClubHub: that switches capture off until you open the app again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                }) { Text("Open battery settings") }
            }
            if (groupCount == 0) {
                Text(
                    "You have not registered any groups yet, so every WhatsApp notification is ignored.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Also accept title-only matches", fontWeight = FontWeight.Medium)
                    Text(
                        "For when WhatsApp puts the group name only in the notification title with no group marker. The title must still match a registered entry. If the list below shows your groups arriving with a group marker (groupFlag=true or conv=a number), turn this off: keyword entries could otherwise also catch one-to-one chats whose contact name contains the keyword. These are never auto-dismissed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = titleOnly,
                    onCheckedChange = {
                        titleOnly = it
                        Prefs.setAcceptTitleOnly(context, it)
                    }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = {
                    reconnectNote = if (requestReconnect(context)) "Reconnect requested. Give it a few seconds." else "Could not request a reconnect."
                }) { Text("Reconnect") }
                TextButton(onClick = {
                    CaptureLog.clear()
                    reconnectNote = null
                }) { Text("Clear log") }
            }
            reconnectNote?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

            Text("Recent decisions", fontWeight = FontWeight.SemiBold)
            if (entries.isEmpty()) {
                Text(
                    "Nothing yet. Each WhatsApp notification that reaches ClubHub will be listed here with the reason it was captured or ignored.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            entries.take(12).forEach { e ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${formatClock(e.time)} · ${humanStage(e)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "${e.reason} · field=${e.field ?: "-"} · groupFlag=${e.groupFlag} · style=${e.hasMessagingStyle} · ${e.titleFields}" +
                            (e.saved?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    e.nearMiss?.let { (seen, registered) ->
                        Text(
                            "WhatsApp sent '$seen' (${seen.length} characters). You registered '$registered' (${registered.length} characters).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

private fun humanStage(e: CaptureLog.Entry): String = when {
    e.stage == "parsed" ->
        "Captured ${e.messageCount} message${if (e.messageCount == 1) "" else "s"}" +
            if (e.confidence == "TITLE_ONLY") " (title-only match)" else ""
    e.stage == "dropped_group_summary" -> "Ignored: WhatsApp summary notification"
    e.stage == "dropped_ongoing" -> "Ignored: ongoing WhatsApp notification"
    e.stage == "dropped_title_only_disabled" -> "Held back: title matched but the switch above is off"
    e.stage == "dropped_no_message_text" -> "Matched your group, but no readable message text"
    e.reason == "title_close_but_not_exact" -> "Ignored: title is close to a registered group but not equal"
    e.reason == "no_registered_groups" -> "Ignored: no groups registered"
    e.reason == "no_title_fields" -> "Ignored: notification had no title fields"
    e.stage == "dropped_no_match" -> "Ignored: not one of your registered groups"
    else -> e.stage
}

private fun formatClock(timestamp: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))

/** Disabling then re-enabling the service component makes Android bind it again. */
private fun requestReconnect(context: Context): Boolean = runCatching {
    val component = ComponentName(context, ClubNotificationListener::class.java)
    val pm = context.packageManager
    pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    pm.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
}.isSuccess
