package com.example.clubhub

import java.util.UUID

/** EXACT: the whole WhatsApp group title must equal the entry. KEYWORD: any group title containing the entry. */
enum class MatchMode { EXACT, KEYWORD }

data class ClubGroup(
    val id: String = UUID.randomUUID().toString(),
    val clubName: String,
    /** The exact title, or the keyword when [matchMode] is KEYWORD. */
    val groupTitle: String,
    val matchMode: MatchMode = MatchMode.EXACT
)

data class CapturedMessage(
    val id: Long,
    val clubName: String,
    val groupTitle: String,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val category: String,
    val important: Boolean,
    val handled: Boolean,
    val eventAt: Long?
)

data class ParsedChatMessage(
    val clubName: String,
    val groupTitle: String,
    val sender: String,
    val body: String,
    val timestamp: Long,
    val sourcePackage: String,
    val category: String,
    val important: Boolean,
    val eventAt: Long?
)
