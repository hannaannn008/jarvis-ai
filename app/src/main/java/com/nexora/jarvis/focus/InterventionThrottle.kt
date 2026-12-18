package com.nexora.jarvis.focus

/**
 * Persistent-policy core for Guardian notifications.
 * Limits repeat nudges across service restarts without changing Hold Fast enforcement.
 */
internal class InterventionThrottle(
    private val cooldownMs: Long = 120_000L,
    private val maxPerLocalDay: Int = 6
) {
    data class State(
        val lastInterventionAtMs: Long = 0L,
        val localDay: String = "",
        val interventionsToday: Int = 0
    )

    fun canIntervene(nowMs: Long, localDay: String, state: State): Boolean {
        if (nowMs <= 0L || localDay.isBlank()) return false
        val countToday = if (state.localDay == localDay) state.interventionsToday else 0
        if (countToday >= maxPerLocalDay) return false
        if (state.lastInterventionAtMs > 0L) {
            // Fail closed if the wall clock moves backwards; do not bypass the cooldown.
            if (nowMs < state.lastInterventionAtMs) return false
            if (nowMs - state.lastInterventionAtMs < cooldownMs) return false
        }
        return true
    }

    fun record(nowMs: Long, localDay: String, state: State): State {
        require(nowMs > 0L) { "nowMs must be positive" }
        require(localDay.isNotBlank()) { "localDay must not be blank" }
        val previousCount = if (state.localDay == localDay) state.interventionsToday else 0
        return State(
            lastInterventionAtMs = nowMs,
            localDay = localDay,
            interventionsToday = (previousCount + 1).coerceAtMost(maxPerLocalDay)
        )
    }
}
