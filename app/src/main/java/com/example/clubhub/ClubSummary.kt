package com.example.clubhub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What is going on in one club, worked out from the messages already stored on this phone. */
data class ClubDigest(
    val total: Int,
    val waiting: Int,
    val importantWaiting: Int,
    val lastActivityAt: Long?,
    /** Real WhatsApp group titles with the number of messages still waiting, busiest first. */
    val busiestGroups: List<Pair<String, Int>>,
    /** Waiting messages per category, biggest first. */
    val waitingByCategory: List<Pair<String, Int>>,
    /** Future events: (time, short description), soonest first. */
    val upcoming: List<Pair<Long, String>>,
    /** Newest waiting messages that look important. */
    val needsAttention: List<CapturedMessage>
)

object ClubDigestBuilder {
    fun build(messages: List<CapturedMessage>, now: Long = System.currentTimeMillis()): ClubDigest {
        val waitingList = messages.filter { !it.handled }

        val upcoming = messages
            .filter { (it.eventAt ?: 0L) >= now }
            .distinctBy { "${it.eventAt}|${it.groupTitle}" }
            .sortedBy { it.eventAt ?: Long.MAX_VALUE }
            .take(3)
            .map { (it.eventAt ?: 0L) to snippet(it.body) }

        return ClubDigest(
            total = messages.size,
            waiting = waitingList.size,
            importantWaiting = waitingList.count { it.important },
            lastActivityAt = messages.maxOfOrNull { it.receivedAt },
            busiestGroups = waitingList.groupingBy { it.groupTitle }.eachCount()
                .toList().sortedByDescending { it.second }.take(3),
            waitingByCategory = waitingList.groupingBy { it.category }.eachCount()
                .toList().sortedByDescending { it.second },
            upcoming = upcoming,
            needsAttention = waitingList.filter { it.important }
                .sortedByDescending { it.receivedAt }.take(3)
        )
    }

    /** First line of a message, whitespace collapsed, cut to a card-friendly length. */
    fun snippet(body: String, max: Int = 90): String {
        val line = body.trim().lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
            .replace(Regex("""\s+"""), " ")
        return if (line.length <= max) line else line.take(max - 1).trimEnd() + "…"
    }
}

private fun summaryTime(timestamp: Long): String =
    SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()).format(Date(timestamp))

/**
 * Shown at the top of a club's page. It is a rule-based digest built on the phone: no AI,
 * nothing is uploaded. Turns green once every message in the club is handled.
 */
@Composable
fun ClubSummaryCard(clubName: String, messages: List<CapturedMessage>) {
    val digest = remember(messages) { ClubDigestBuilder.build(messages) }
    val allClear = digest.total > 0 && digest.waiting == 0

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (allClear) Color(0xFFE3F5E5) else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (allClear) Color(0xFF123A1A) else MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("$clubName at a glance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Built on this phone from captured messages. No AI, nothing is uploaded.",
                style = MaterialTheme.typography.labelSmall
            )

            if (digest.total == 0) {
                Text("No messages captured for this club yet.")
                return@Column
            }

            Text(
                if (allClear) "All caught up: all ${digest.total} messages are handled."
                else "${digest.waiting} of ${digest.total} messages are still waiting, ${digest.importantWaiting} of them look important.",
                fontWeight = FontWeight.Medium
            )

            if (digest.waitingByCategory.isNotEmpty()) {
                Text(
                    "Waiting by type: " + digest.waitingByCategory.joinToString(" · ") { "${it.second} ${it.first}" },
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (digest.upcoming.isNotEmpty()) {
                Text("Coming up", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                digest.upcoming.forEach { (at, text) ->
                    Text("• ${summaryTime(at)}: $text", style = MaterialTheme.typography.bodySmall)
                }
            }

            if (digest.needsAttention.isNotEmpty()) {
                Text("Needs attention", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                digest.needsAttention.forEach { m ->
                    Text(
                        "• ${m.sender} (${m.category}): ${ClubDigestBuilder.snippet(m.body)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (digest.busiestGroups.size > 1) {
                Text(
                    "Busiest groups: " + digest.busiestGroups.joinToString(" · ") { "${it.first} (${it.second})" },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            digest.lastActivityAt?.let {
                Text("Last activity: ${summaryTime(it)}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
