package com.example.clubhub

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.DateTimeException
import java.util.Locale

object MessageClassifier {
    private val categoryRules = listOf(
        "Changes" to Regex("\\b(rescheduled|postponed|cancelled|canceled|new time|change of venue|updated venue)\\b", RegexOption.IGNORE_CASE),
        "Selection" to Regex("\\b(interview|shortlisted|shortlisted|selection|selected|results?|round [0-9ivx]+)\\b", RegexOption.IGNORE_CASE),
        "Deadlines" to Regex("\\b(deadline|last date|due date|submit by|submission closes|closing date|by tonight|by today)\\b", RegexOption.IGNORE_CASE),
        "Meetings" to Regex("\\b(meeting|meetup|meet-up|gathering|call|orientation|induction|reporting time|venue)\\b", RegexOption.IGNORE_CASE),
        "Registration" to Regex("\\b(register|registration|form|rsvp|confirm attendance|sign up)\\b", RegexOption.IGNORE_CASE),
        "Tasks" to Regex("\\b(task|assignment|deliverable|volunteer|responsibility|prepare|bring your)\\b", RegexOption.IGNORE_CASE)
    )

    private val dateOrTime = Regex(
        "\\b(today|tomorrow|tonight|\\d{1,2}(?:st|nd|rd|th)?\\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*|\\d{1,2}[/-]\\d{1,2})\\b|\\b\\d{1,2}([:.]\\d{2})?\\s?(am|pm)\\b",
        RegexOption.IGNORE_CASE
    )
    private val linkPattern = Regex("https?://\\S+|\\b(?:forms\\.gle|meet\\.google\\.com|zoom\\.us|docs\\.google\\.com)/?\\S*", RegexOption.IGNORE_CASE)
    private val groupPing = Regex("@(everyone|all)\\b", RegexOption.IGNORE_CASE)

    data class Result(val category: String, val important: Boolean, val reason: String)

    fun classify(text: String): Result {
        val rule = categoryRules.firstOrNull { it.second.containsMatchIn(text) }
        val hasDateTime = dateOrTime.containsMatchIn(text)
        val hasLink = linkPattern.containsMatchIn(text)
        val hasPing = groupPing.containsMatchIn(text)
        val important = rule != null || hasDateTime || hasLink || hasPing
        val category = when {
            rule != null -> rule.first
            hasLink -> "Links"
            hasDateTime -> "Date / time"
            hasPing -> "Attention"
            else -> "General"
        }
        val reason = when {
            rule != null -> "Matched ${rule.first.lowercase(Locale.getDefault())} language"
            hasLink -> "Contains a link"
            hasDateTime -> "Contains a possible date or time"
            hasPing -> "Mentions everyone"
            else -> "No priority pattern detected"
        }
        return Result(category, important, reason)
    }
}

/** Conservative event extraction: requires both a recognisable future date and a clock time. */
object EventTimeParser {
    private val monthNames = mapOf(
        "jan" to 1, "january" to 1, "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3, "apr" to 4, "april" to 4,
        "may" to 5, "jun" to 6, "june" to 6, "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8, "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10, "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12
    )

    private val relativeDate = Regex("\\b(today|tomorrow)\\b", RegexOption.IGNORE_CASE)
    private val namedDate = Regex(
        "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?:\\s+(\\d{4}))?\\b",
        RegexOption.IGNORE_CASE
    )
    // Numeric dates are interpreted in Indian day/month order.
    private val numericDate = Regex("\\b(\\d{1,2})[/-](\\d{1,2})(?:[/-](\\d{2,4}))?\\b")
    private val amPmTime = Regex("\\b(?:at\\s*)?(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm)\\b", RegexOption.IGNORE_CASE)
    private val twentyFourHourTime = Regex("\\bat\\s+([01]?\\d|2[0-3]):([0-5]\\d)\\b", RegexOption.IGNORE_CASE)

    fun eventTimestamp(text: String, now: LocalDate = LocalDate.now()): Long? {
        val date = parseDate(text, now) ?: return null
        val time = parseTime(text) ?: return null
        return try {
            val result = date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (result <= System.currentTimeMillis()) null else result
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun parseDate(text: String, now: LocalDate): LocalDate? {
        relativeDate.find(text)?.let { match ->
            return when (match.value.lowercase(Locale.ROOT)) {
                "today" -> now
                "tomorrow" -> now.plusDays(1)
                else -> null
            }
        }

        namedDate.find(text)?.let { match ->
            val day = match.groupValues[1].toIntOrNull() ?: return null
            val monthToken = match.groupValues[2].lowercase(Locale.ROOT)
            val monthKey = when {
                monthToken.startsWith("jan") -> "jan"
                monthToken.startsWith("feb") -> "feb"
                monthToken.startsWith("mar") -> "mar"
                monthToken.startsWith("apr") -> "apr"
                monthToken.startsWith("may") -> "may"
                monthToken.startsWith("jun") -> "jun"
                monthToken.startsWith("jul") -> "jul"
                monthToken.startsWith("aug") -> "aug"
                monthToken.startsWith("sep") -> "sep"
                monthToken.startsWith("oct") -> "oct"
                monthToken.startsWith("nov") -> "nov"
                else -> "dec"
            }
            val month = monthNames[monthKey] ?: return null
            val explicitYear = match.groupValues[3].toIntOrNull()
            val year = explicitYear ?: now.year
            val candidate = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
            return if (explicitYear == null && candidate.isBefore(now)) null else candidate
        }

        numericDate.find(text)?.let { match ->
            val day = match.groupValues[1].toIntOrNull() ?: return null
            val month = match.groupValues[2].toIntOrNull() ?: return null
            val yearText = match.groupValues[3]
            val year = when {
                yearText.isBlank() -> now.year
                yearText.length == 2 -> 2000 + (yearText.toIntOrNull() ?: return null)
                else -> yearText.toIntOrNull() ?: return null
            }
            val candidate = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
            return if (yearText.isBlank() && candidate.isBefore(now)) null else candidate
        }
        return null
    }

    private fun parseTime(text: String): LocalTime? {
        amPmTime.find(text)?.let { match ->
            val rawHour = match.groupValues[1].toIntOrNull() ?: return null
            val minute = match.groupValues[2].ifBlank { "0" }.toIntOrNull() ?: return null
            val suffix = match.groupValues[3].lowercase(Locale.ROOT)
            if (rawHour !in 1..12 || minute !in 0..59) return null
            val hour = when {
                suffix == "am" && rawHour == 12 -> 0
                suffix == "pm" && rawHour != 12 -> rawHour + 12
                else -> rawHour
            }
            return runCatching { LocalTime.of(hour, minute) }.getOrNull()
        }
        twentyFourHourTime.find(text)?.let { match ->
            val hour = match.groupValues[1].toIntOrNull() ?: return null
            val minute = match.groupValues[2].toIntOrNull() ?: return null
            return runCatching { LocalTime.of(hour, minute) }.getOrNull()
        }
        return null
    }
}
