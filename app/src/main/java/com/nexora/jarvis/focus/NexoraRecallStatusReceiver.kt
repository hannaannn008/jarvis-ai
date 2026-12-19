package com.nexora.jarvis.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate

/** Strict parser for the small, non-sensitive daily recall summary published by Nexora. */
data class NexoraRecallStatus(
    val localDate: LocalDate,
    val morning: Boolean,
    val afternoon: Boolean,
    val night: Boolean
) {
    val completedCount: Int
        get() = listOf(morning, afternoon, night).count { it }

    companion object {
        fun merge(existing: NexoraRecallStatus?, incoming: NexoraRecallStatus): NexoraRecallStatus {
            if (existing == null || incoming.localDate.isAfter(existing.localDate)) return incoming
            if (incoming.localDate.isBefore(existing.localDate)) return existing
            return NexoraRecallStatus(
                localDate = existing.localDate,
                morning = existing.morning || incoming.morning,
                afternoon = existing.afternoon || incoming.afternoon,
                night = existing.night || incoming.night
            )
        }

        const val ACTION = "com.jeememory.recall.action.RECALL_STATUS"
        const val PERMISSION = "com.nexora.jarvis.permission.RECEIVE_NEXORA_STATUS"
        const val SCHEMA_VERSION = 1

        fun parse(
            schemaVersion: Int,
            date: String?,
            count: Int,
            morning: Boolean,
            afternoon: Boolean,
            night: Boolean,
            today: LocalDate = LocalDate.now()
        ): NexoraRecallStatus? {
            if (schemaVersion != SCHEMA_VERSION || date.isNullOrBlank() || count !in 0..3) return null
            val parsed = try { LocalDate.parse(date) } catch (_: Exception) { return null }
            if (parsed.isBefore(today.minusDays(1)) || parsed.isAfter(today)) return null
            val status = NexoraRecallStatus(parsed, morning, afternoon, night)
            if (status.completedCount != count) return null
            return status
        }
    }
}

/**
 * The manifest requires a signature-level permission. Nexora and JARVIS release APKs
 * must therefore be signed with the same owner-controlled certificate.
 */
class NexoraRecallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != NexoraRecallStatus.ACTION) return
        val status = NexoraRecallStatus.parse(
            schemaVersion = intent.getIntExtra("schema_version", -1),
            date = intent.getStringExtra("local_date"),
            count = intent.getIntExtra("completed_count", -1),
            morning = intent.getBooleanExtra("morning", false),
            afternoon = intent.getBooleanExtra("afternoon", false),
            night = intent.getBooleanExtra("night", false)
        ) ?: return

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existingDate = prefs.getString(KEY_DATE, null)?.let {
            try { LocalDate.parse(it) } catch (_: Exception) { null }
        }
        val existing = existingDate?.let {
            NexoraRecallStatus(
                it,
                prefs.getBoolean(KEY_MORNING, false),
                prefs.getBoolean(KEY_AFTERNOON, false),
                prefs.getBoolean(KEY_NIGHT, false)
            )
        }
        val merged = NexoraRecallStatus.merge(existing, status)
        prefs.edit()
            .putString(KEY_DATE, merged.localDate.toString())
            .putInt(KEY_COUNT, merged.completedCount)
            .putBoolean(KEY_MORNING, merged.morning)
            .putBoolean(KEY_AFTERNOON, merged.afternoon)
            .putBoolean(KEY_NIGHT, merged.night)
            .apply()
    }

    companion object {
        fun promptSummary(context: Context): String? {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val date = prefs.getString(KEY_DATE, null) ?: return null
            if (date != LocalDate.now().toString()) return null
            val count = prefs.getInt(KEY_COUNT, 0)
            val morning = prefs.getBoolean(KEY_MORNING, false)
            val afternoon = prefs.getBoolean(KEY_AFTERNOON, false)
            val night = prefs.getBoolean(KEY_NIGHT, false)
            return "$date: completed=$count/3; morning=$morning; afternoon=$afternoon; night=$night"
        }

        const val PREFS = "nexora_recall_status"
        const val KEY_DATE = "local_date"
        const val KEY_COUNT = "completed_count"
        const val KEY_MORNING = "morning"
        const val KEY_AFTERNOON = "afternoon"
        const val KEY_NIGHT = "night"
    }
}
