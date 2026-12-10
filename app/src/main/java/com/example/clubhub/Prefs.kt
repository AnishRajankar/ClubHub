package com.example.clubhub

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Small local preferences store. No club names or message content leave this device. */
object Prefs {
    private const val FILE = "clubhub_preferences_v2"
    private const val GROUPS = "registered_groups_json"
    private const val AUTO_DISMISS = "auto_dismiss_captured_notifications"
    private const val ACCEPT_TITLE_ONLY = "accept_title_only_matches"

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun groups(context: Context): List<ClubGroup> {
        val raw = prefs(context).getString(GROUPS, "[]") ?: "[]"
        return try {
            val json = JSONArray(raw)
            buildList {
                for (i in 0 until json.length()) {
                    val item = json.optJSONObject(i) ?: continue
                    val clubName = item.optString("clubName").trim()
                    val groupTitle = item.optString("groupTitle").trim()
                    val mode = if (item.optString("matchMode") == "KEYWORD") MatchMode.KEYWORD else MatchMode.EXACT
                    if (clubName.isNotBlank() && groupTitle.isNotBlank()) {
                        add(
                            ClubGroup(
                                id = item.optString("id").ifBlank { "group-$i" },
                                clubName = clubName,
                                groupTitle = groupTitle,
                                matchMode = mode
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveGroups(context: Context, groups: List<ClubGroup>) {
        val json = JSONArray()
        groups.forEach { group ->
            json.put(
                JSONObject()
                    .put("id", group.id)
                    .put("clubName", group.clubName)
                    .put("groupTitle", group.groupTitle)
                    .put("matchMode", group.matchMode.name)
            )
        }
        prefs(context).edit().putString(GROUPS, json.toString()).apply()
    }

    fun autoDismiss(context: Context): Boolean =
        prefs(context).getBoolean(AUTO_DISMISS, false)

    fun setAutoDismiss(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(AUTO_DISMISS, enabled).apply()
    }

    /**
     * When WhatsApp exposes the group name only in the plain notification title (no conversation
     * title and no group flag), accept it if it equals a registered title exactly. These items are
     * never auto-dismissed. ON by default; turn it off in Clubs & setup for stricter matching.
     */
    fun acceptTitleOnly(context: Context): Boolean =
        prefs(context).getBoolean(ACCEPT_TITLE_ONLY, true)

    fun setAcceptTitleOnly(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(ACCEPT_TITLE_ONLY, enabled).apply()
    }

    /** Ignores case, repeated spaces, non-breaking spaces and invisible direction marks. */
    fun normalizeGroupTitle(value: String): String = GroupMatcher.normalize(value)
}
