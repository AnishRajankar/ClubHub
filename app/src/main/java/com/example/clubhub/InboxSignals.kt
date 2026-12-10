package com.example.clubhub

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** Tiny main-thread revision signal used by Compose to refresh after background captures. */
object InboxSignals {
    var revision by mutableIntStateOf(0)
        private set

    private val mainHandler = Handler(Looper.getMainLooper())

    fun changed() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            revision++
        } else {
            mainHandler.post { revision++ }
        }
    }
}
