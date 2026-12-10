package com.example.clubhub

import java.text.Normalizer
import java.util.Locale

/**
 * Everything the matcher is allowed to look at: only title-like fields and the group flag.
 * No message text ever enters this class.
 */
data class TitleSignals(
    val styleConversationTitle: String?,
    val extraConversationTitle: String?,
    val extraTitle: String?,
    val groupFlag: Boolean,
    val hasMessagingStyle: Boolean
)

enum class Confidence {
    /** Exact registered title found in a conversation-title field, or in the title with a group flag. */
    HIGH,

    /** Exact registered title found only in the plain notification title, with no group evidence. */
    TITLE_ONLY,

    NONE
}

data class MatchVerdict(
    val group: ClubGroup?,
    val confidence: Confidence,
    /** Short code explaining the decision, safe to log. */
    val reason: String,
    /** Which notification field matched, e.g. "conversationTitle". */
    val field: String?,
    /** Set only when a title is *almost* a registered one: the WhatsApp text and the registered text. */
    val nearMiss: Pair<String, String>?,
    /** The real WhatsApp group title that matched (for a keyword entry this is the full group name). */
    val matchedText: String? = null
)

object GroupMatcher {
    private val countSuffix = Regex("""\s*\(\d+\s+(?:new\s+)?messages?\)\s*$""", RegexOption.IGNORE_CASE)
    private val invisible = Regex("""\p{Cf}""")
    private val spaces = Regex("""\s+""")

    /** Ignores case, repeated spaces, non-breaking spaces and invisible direction marks. */
    fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .replace(invisible, "")
            .replace(spaces, " ")
            .trim()
            .lowercase(Locale.ROOT)

    /** Candidate titles as (field, text), in priority order. */
    fun candidates(signals: TitleSignals): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        signals.styleConversationTitle?.takeIf { it.isNotBlank() }?.let { out += "conversationTitle" to it }
        signals.extraConversationTitle?.takeIf { it.isNotBlank() }?.let { out += "extraConversationTitle" to it }
        val title = signals.extraTitle?.replace(countSuffix, "")?.trim()?.takeIf { it.isNotBlank() }
        if (title != null) {
            out += "title" to title
            // Some WhatsApp builds use "Sender @ Group name".
            val at = title.lastIndexOf(" @ ")
            if (at >= 0 && at + 3 < title.length) out += "title(after @)" to title.substring(at + 3).trim()
        }
        return out
    }

    /**
     * Finds the entry for one normalised WhatsApp title. An exact entry always beats a keyword.
     * Among keyword entries the longest (most specific) keyword wins. Returns (entry, wasExact).
     */
    private fun findGroup(normalizedTitle: String, groups: List<ClubGroup>): Pair<ClubGroup, Boolean>? {
        if (normalizedTitle.isEmpty()) return null
        val exact = groups.firstOrNull { normalize(it.groupTitle) == normalizedTitle }
        if (exact != null) return exact to true
        var best: ClubGroup? = null
        var bestLength = 0
        for (g in groups) {
            if (g.matchMode != MatchMode.KEYWORD) continue
            val keyword = normalize(g.groupTitle)
            if (keyword.isNotEmpty() && keyword.length > bestLength && normalizedTitle.contains(keyword)) {
                best = g
                bestLength = keyword.length
            }
        }
        return best?.let { it to false }
    }

    fun decide(signals: TitleSignals, groups: List<ClubGroup>): MatchVerdict {
        if (groups.isEmpty()) return MatchVerdict(null, Confidence.NONE, "no_registered_groups", null, null)
        val candidates = candidates(signals)
        if (candidates.isEmpty()) return MatchVerdict(null, Confidence.NONE, "no_title_fields", null, null)

        var fallback: MatchVerdict? = null
        for ((field, text) in candidates) {
            val hit = findGroup(normalize(text), groups) ?: continue
            val group = hit.first
            val kind = if (hit.second) "exact" else "keyword"
            val isConversationField = field.endsWith("onversationTitle")
            if (isConversationField || signals.groupFlag) {
                val why = when {
                    isConversationField && signals.groupFlag -> "${kind}_conversation_title_with_group_flag"
                    isConversationField -> "${kind}_conversation_title_flag_missing"
                    else -> "${kind}_title_with_group_flag"
                }
                return MatchVerdict(group, Confidence.HIGH, why, field, null, text)
            }
            if (fallback == null) {
                fallback = MatchVerdict(group, Confidence.TITLE_ONLY, "${kind}_title_without_group_evidence", field, null, text)
            }
        }
        if (fallback != null) return fallback

        // No exact match. Report a near miss only when the text is similar to a registered title,
        // so unrelated personal chat names are never surfaced.
        for ((_, text) in candidates) {
            val n = normalize(text)
            if (n.isEmpty()) continue
            val close = groups.filter { it.matchMode == MatchMode.EXACT }.firstOrNull {
                val t = normalize(it.groupTitle)
                t.isNotEmpty() && (n.contains(t) || t.contains(n))
            }
            if (close != null) {
                return MatchVerdict(null, Confidence.NONE, "title_close_but_not_exact", null, text to close.groupTitle)
            }
        }
        return MatchVerdict(null, Confidence.NONE, "title_not_registered", null, null)
    }
}
