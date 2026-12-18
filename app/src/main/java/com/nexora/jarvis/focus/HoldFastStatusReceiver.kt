package com.nexora.jarvis.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Validated, bounded Hold Fast heartbeat. This is a read-only signal; Hold Fast remains
 * the sole authority for focus restrictions and enforcement.
 */
data class HoldFastStatusPayload(
    val active: Boolean,
    val checkedAt: Long,
    val title: String,
    val detail: String,
    val kind: String
) {
    companion object {
        const val SCHEMA_VERSION = 1
        const val MAX_TITLE_CHARS = 160
        const val MAX_DETAIL_CHARS = 240
        const val MAX_KIND_CHARS = 24
        const val MAX_ACCEPTED_AGE_MS = 2 * 60 * 1000L
        const val MAX_FUTURE_SKEW_MS = 60 * 1000L
        val ALLOWED_KINDS = setOf("INSTANT", "SCHEDULED", "BYPASS", "VACATION", "BREAK")

        fun parse(
            schemaVersion: Int,
            checkedAt: Long,
            active: Boolean,
            title: String?,
            detail: String?,
            kind: String?,
            now: Long,
            previousTimestamp: Long
        ): HoldFastStatusPayload? {
            if (schemaVersion != SCHEMA_VERSION || now <= 0L || checkedAt <= 0L) return null
            if (checkedAt < previousTimestamp) return null
            if (checkedAt > now && checkedAt - now > MAX_FUTURE_SKEW_MS) return null
            if (checkedAt <= now && now - checkedAt > MAX_ACCEPTED_AGE_MS) return null

            val safeTitle = title?.trim() ?: return null
            val safeDetail = detail ?: ""
            val safeKind = kind ?: return null
            if (safeTitle.isBlank() || safeTitle.length > MAX_TITLE_CHARS ||
                safeDetail.length > MAX_DETAIL_CHARS || safeKind.length > MAX_KIND_CHARS ||
                safeKind !in ALLOWED_KINDS
            ) return null
            if (safeTitle.any { it.isISOControl() } || safeDetail.any { it.isISOControl() }) return null

            return HoldFastStatusPayload(active, checkedAt, safeTitle, safeDetail, safeKind)
        }
    }
}

/** Receives only a bounded, timestamp-validated focus/break heartbeat. */
class HoldFastStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION) return

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val payload = HoldFastStatusPayload.parse(
            schemaVersion = intent.getIntExtra("schema_version", -1),
            checkedAt = intent.getLongExtra("checked_at_ms", 0L),
            active = intent.getBooleanExtra("focus_active", false),
            title = intent.getStringExtra("focus_title"),
            detail = intent.getStringExtra("focus_detail"),
            kind = intent.getStringExtra("focus_kind"),
            now = System.currentTimeMillis(),
            previousTimestamp = prefs.getLong(KEY_CHECKED_AT, 0L)
        ) ?: return

        prefs.edit()
            .putBoolean(KEY_ACTIVE, payload.active)
            .putLong(KEY_CHECKED_AT, payload.checkedAt)
            .putString(KEY_TITLE, payload.title)
            .putString(KEY_DETAIL, payload.detail)
            .putString(KEY_KIND, payload.kind)
            .apply()
    }

    companion object {
        data class Summary(val active: Boolean, val checkedAt: Long, val text: String)

        fun currentSummary(context: Context): Summary? {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val checkedAt = prefs.getLong(KEY_CHECKED_AT, 0L)
            val now = System.currentTimeMillis()
            if (checkedAt <= 0L || now < checkedAt ||
                now - checkedAt > HoldFastStatusPayload.MAX_ACCEPTED_AGE_MS
            ) return null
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
    }
}
