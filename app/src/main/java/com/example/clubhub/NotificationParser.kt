package com.example.clubhub

import android.app.Notification
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

/**
 * Turns a WhatsApp notification into captured messages, but only for exact registered group
 * titles. Every call returns a [Result] that says what was decided and why, so a rejected
 * notification is never a silent mystery. Message text is never part of the explanation.
 */
object NotificationParser {
    private val allowedPackages = setOf("com.whatsapp", "com.whatsapp.w4b")
    private val senderPrefix = Regex("""^([^:\n]{1,40}):\s+(\S[\s\S]*)$""")

    data class Result(
        val messages: List<ParsedChatMessage>,
        /** "parsed" or a "dropped_*" code. */
        val stage: String,
        val verdict: MatchVerdict?,
        val signals: TitleSignals?
    ) {
        val groupFlag: Boolean get() = signals?.groupFlag == true
    }

    private fun dropped(stage: String, verdict: MatchVerdict? = null, signals: TitleSignals? = null) =
        Result(emptyList(), stage, verdict, signals)

    fun parse(
        sbn: StatusBarNotification,
        registeredGroups: List<ClubGroup>,
        acceptTitleOnly: Boolean
    ): Result {
        if (sbn.packageName !in allowedPackages) return dropped("dropped_package")

        val notification = sbn.notification ?: return dropped("dropped_no_notification")
        if (sbn.isOngoing) return dropped("dropped_ongoing")
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return dropped("dropped_group_summary")

        val extras = notification.extras ?: return dropped("dropped_no_extras")
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)

        // The group flag only counts when it is explicitly true. When it is missing, an exact
        // registered title in a conversation-title field is still accepted (see GroupMatcher).
        val signals = TitleSignals(
            styleConversationTitle = style?.conversationTitle?.toString(),
            extraConversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            extraTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            groupFlag = (style?.isGroupConversation == true) ||
                extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false),
            hasMessagingStyle = style != null
        )

        val verdict = GroupMatcher.decide(signals, registeredGroups)
        val group = verdict.group ?: return dropped("dropped_no_match", verdict, signals)
        if (verdict.confidence == Confidence.TITLE_ONLY && !acceptTitleOnly) {
            return dropped("dropped_title_only_disabled", verdict, signals)
        }

        val packageName = sbn.packageName
        // For a keyword entry this is the real WhatsApp group name, not the keyword.
        val shownTitle = verdict.matchedText?.trim()?.takeIf { it.isNotBlank() } ?: group.groupTitle
        val parsed = mutableListOf<ParsedChatMessage>()

        if (style != null) {
            style.messages.forEach { message ->
                val body = message.text?.toString()?.trim().orEmpty()
                if (body.isBlank()) return@forEach
                val sender = message.person?.name?.toString()?.trim().orEmpty().ifBlank { "Unknown sender" }
                val timestamp = message.timestamp.takeIf { it > 0L } ?: sbn.postTime
                parsed += makeMessage(group, shownTitle, sender, body, timestamp, packageName)
            }
        }

        if (parsed.isEmpty()) {
            parsed += parseLegacyMessageBundles(
                extras = extras,
                fallbackSender = signals.extraTitle?.trim().orEmpty().ifBlank { "Unknown sender" },
                group = group,
                shownTitle = shownTitle,
                postTime = sbn.postTime,
                packageName = packageName
            )
        }

        if (parsed.isEmpty()) {
            val raw = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
                    ?.takeIf { it.isNotBlank() }
            if (raw != null) {
                // WhatsApp often shows group text as "Sender: message".
                val split = senderPrefix.find(raw)
                val sender = split?.groupValues?.get(1)?.trim()
                    ?: signals.extraTitle?.trim().orEmpty().ifBlank { "Unknown sender" }
                val body = split?.groupValues?.get(2)?.trim() ?: raw
                parsed += makeMessage(group, shownTitle, sender, body, sbn.postTime, packageName)
            }
        }

        val distinct = parsed.distinctBy { "${it.timestamp}|${it.sender}|${it.body}" }
        return Result(distinct, if (distinct.isEmpty()) "dropped_no_message_text" else "parsed", verdict, signals)
    }

    @Suppress("DEPRECATION")
    private fun parseLegacyMessageBundles(
        extras: Bundle,
        fallbackSender: String,
        group: ClubGroup,
        shownTitle: String,
        postTime: Long,
        packageName: String
    ): List<ParsedChatMessage> {
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return emptyList()
        return messages.mapNotNull { parcelable ->
            val bundle = parcelable as? Bundle ?: return@mapNotNull null
            val body = bundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            if (body.isBlank()) return@mapNotNull null
            val sender = bundle.getCharSequence("sender")?.toString()?.trim()
                ?.ifBlank { fallbackSender } ?: fallbackSender
            val timestamp = bundle.getLong("time", postTime).takeIf { it > 0L } ?: postTime
            makeMessage(group, shownTitle, sender, body, timestamp, packageName)
        }
    }

    private fun makeMessage(
        group: ClubGroup,
        shownTitle: String,
        sender: String,
        body: String,
        timestamp: Long,
        packageName: String
    ): ParsedChatMessage {
        val classification = MessageClassifier.classify(body)
        return ParsedChatMessage(
            clubName = group.clubName,
            groupTitle = shownTitle,
            sender = sender,
            body = body,
            timestamp = timestamp,
            sourcePackage = packageName,
            category = classification.category,
            important = classification.important,
            eventAt = EventTimeParser.eventTimestamp(body),
        )
    }
}
