package com.nexora.jarvis.focus

import com.nexora.jarvis.brain.ActivityKind

/** Local deterministic gate: only one nudge per continuous visit to a configured distraction app. */
internal class SustainedDistractionGate(
    private val gracePeriodMs: Long = 20_000L
) {
    private var trackedPackage: String? = null
    private var startedAt = 0L
    private var notified = false

    fun shouldIntervene(packageName: String?, kind: ActivityKind, now: Long): Boolean {
        if (packageName.isNullOrBlank() || kind == ActivityKind.UNKNOWN) {
            reset()
            return false
        }
        if (packageName != trackedPackage) {
            trackedPackage = packageName
            startedAt = now
            notified = false
            return false
        }
        if (!notified && now >= startedAt && now - startedAt >= gracePeriodMs) {
            notified = true
            return true
        }
        return false
    }

    fun reset() {
        trackedPackage = null
        startedAt = 0L
        notified = false
    }
}
