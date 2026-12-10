package com.example.clubhub

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * In-memory diagnostics (never written to disk, never contains message text). It answers the
 * question "where did my notification go?": was the listener connected, did WhatsApp
 * notifications arrive at all, and why was each one kept or ignored.
 */
object CaptureLog {
    data class Entry(
        val time: Long,
        val stage: String,
        val reason: String,
        val field: String?,
        val confidence: String?,
        val groupFlag: Boolean,
        val hasMessagingStyle: Boolean,
        /** Which title fields existed and how long they were, e.g. "conv=– extraConv=– title=18". */
        val titleFields: String,
        val messageCount: Int,
        val saved: String?,
        /** (what WhatsApp sent, what you registered) when the two are nearly equal. */
        val nearMiss: Pair<String, String>?
    )

    data class Stats(val total: Int = 0, val whatsApp: Int = 0, val lastWhatsAppAt: Long = 0L)

    var revision by mutableIntStateOf(0)
        private set

    var listenerConnected by mutableStateOf(false)
        private set

    var stats by mutableStateOf(Stats())
        private set

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val entries = ArrayList<Entry>()
    private const val MAX_ENTRIES = 40

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    fun add(entry: Entry) {
        synchronized(lock) {
            entries.add(0, entry)
            while (entries.size > MAX_ENTRIES) entries.removeAt(entries.size - 1)
        }
        onMain { revision++ }
    }

    fun snapshot(): List<Entry> = synchronized(lock) { entries.toList() }

    fun clear() {
        synchronized(lock) { entries.clear() }
        onMain {
            stats = Stats()
            revision++
        }
    }

    fun setConnected(connected: Boolean) {
        onMain { listenerConnected = connected }
    }

    fun noteSeen(isWhatsApp: Boolean) {
        onMain {
            val s = stats
            stats = Stats(
                total = s.total + 1,
                whatsApp = s.whatsApp + if (isWhatsApp) 1 else 0,
                lastWhatsAppAt = if (isWhatsApp) System.currentTimeMillis() else s.lastWhatsAppAt
            )
        }
    }

    fun describeTitleFields(signals: TitleSignals?): String {
        if (signals == null) return "-"
        fun len(value: String?) = if (value.isNullOrBlank()) "-" else value.length.toString()
        return "conv=${len(signals.styleConversationTitle)} extraConv=${len(signals.extraConversationTitle)} title=${len(signals.extraTitle)}"
    }
}
