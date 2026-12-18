package com.nexora.jarvis.brain

enum class ActivityKind { STUDY, EDUCATIONAL_VIDEO, SOCIAL, ENTERTAINMENT, UNKNOWN }
enum class InterventionLevel { NONE, GENTLE, FIRM, STRICT }

data class MentorDecision(
    val level: InterventionLevel,
    val message: String,
    val shouldRequestHoldFastAction: Boolean
)

/**
 * Deterministic offline fallback. It never claims to know intent with certainty:
 * callers must classify activity from permitted signals and pass confidence.
 */
class MentorBrain {
    fun evaluate(
        activity: ActivityKind,
        confidence: Float,
        repeatedDistractions: Int,
        missionLabel: String
    ): MentorDecision {
        if (confidence !in 0f..1f || confidence < 0.70f) {
            return MentorDecision(
                InterventionLevel.NONE,
                "I don't have enough evidence to interrupt. Stay focused on $missionLabel.",
                false
            )
        }
        return when (activity) {
            ActivityKind.STUDY, ActivityKind.EDUCATIONAL_VIDEO ->
                MentorDecision(InterventionLevel.NONE, "Good. Keep going with $missionLabel.", false)
            ActivityKind.SOCIAL, ActivityKind.ENTERTAINMENT -> when {
                repeatedDistractions >= 3 -> MentorDecision(
                    InterventionLevel.STRICT,
                    "Three detours already. The JEE question is still waiting. Close the feed and solve one problem now.",
                    true
                )
                repeatedDistractions >= 1 -> MentorDecision(
                    InterventionLevel.FIRM,
                    "Another detour? Stop negotiating with the feed. Return to $missionLabel.",
                    true
                )
                else -> MentorDecision(
                    InterventionLevel.GENTLE,
                    "Quick reminder: you planned to work on $missionLabel. Is this app part of that plan?",
                    false
                )
            }
            ActivityKind.UNKNOWN ->
                MentorDecision(InterventionLevel.NONE, "Activity unclear. I won't guess.", false)
        }
    }
}
