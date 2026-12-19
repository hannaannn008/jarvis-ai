package com.nexora.jarvis.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Receives only the current Hold Fast focus/break state over a signature-protected broadcast. */
class HoldFastStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION) return
        if (intent.getIntExtra("schema_version", -1) != 1) return

        val now = System.currentTimeMillis()
        val checkedAt = intent.getLongExtra("checked_at_ms", 0L)
        if (checkedAt <= 0L || checkedAt > now + MAX_FUTURE_SKEW_MS ||
            now - checkedAt > MAX_ACCEPTED_AGE_MS
        ) return

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previousTimestamp = prefs.getLong(KEY_CHECKED_AT, 0L)
        if (checkedAt < previousTimestamp) return

        val title = intent.getStringExtra("focus_title")?.take(160) ?: return
        val detail = intent.getStringExtra("focus_detail")?.take(240) ?: ""
        val kind = intent.getStringExtra("focus_kind")?.take(24) ?: return
        val active = intent.getBooleanExtra("focus_active", false)
        if (kind !in ALLOWED_KINDS) return

        prefs.edit()
            .putBoolean(KEY_ACTIVE, active)
            .putLong(KEY_CHECKED_AT, checkedAt)
            .putString(KEY_TITLE, title)
            .putString(KEY_DETAIL, detail)
            .putString(KEY_KIND, kind)
            .apply()
    }

    companion object {
        data class Summary(val active: Boolean, val checkedAt: Long, val text: String)

        fun currentSummary(context: Context): Summary? {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val checkedAt = prefs.getLong(KEY_CHECKED_AT, 0L)
            val now = System.currentTimeMillis()
            if (checkedAt <= 0L || now < checkedAt || now - checkedAt > MAX_ACCEPTED_AGE_MS) return null
            val active = prefs.getBoolean(KEY_ACTIVE, false)
            val title = prefs.getString(KEY_TITLE, null) ?: return null
            val detail = prefs.getString(KEY_DETAIL, "") ?: ""
            val kind = prefs.getString(KEY_KIND, "BREAK") ?: "BREAK"
            val state = if (active) "FOCUS ACTIVE" else "NOT IN FOCUS"
            return Summary(active, checkedAt, "$state · $title · $detail · $kind")
        }

        const val ACTION = "com.nexora.jarvis.action.HOLDFAST_STATUS"
        const val PREFS = "jarvis_holdfast_status"
        const val KEY_ACTIVE = "focus_active"
        const val KEY_CHECKED_AT = "checked_at_ms"
        const val KEY_TITLE = "focus_title"
        const val KEY_DETAIL = "focus_detail"
        const val KEY_KIND = "focus_kind"
        const val RECEIVE_PERMISSION = "com.nexora.jarvis.permission.RECEIVE_NEXORA_STATUS"
        private const val MAX_ACCEPTED_AGE_MS = 2 * 60 * 1000L
        private const val MAX_FUTURE_SKEW_MS = 60 * 1000L
        private val ALLOWED_KINDS = setOf("INSTANT", "SCHEDULED", "BYPASS", "VACATION", "BREAK")
    }
}
