package com.nexora.jarvis.vision

/** Privacy-first decision layer. Accepts coarse on-device cues, never image data. */
enum class StudyContext { ACTIVE_LECTURE, OTHER_APP, UNKNOWN }
enum class AlertnessCue { ALERT, POSSIBLY_DROWSY, STRONGLY_DROWSY, UNAVAILABLE }
enum class HeadPoseCue { NORMAL, HEAD_DROOP, LYING_OR_RECLINED, UNAVAILABLE }
enum class GuardianDecision { NO_ACTION, RUN_CAMERA_CHECK, GENTLE_CHECK_IN }

data class GuardianSignals(
    val sessionEnabled: Boolean,
    val studyContext: StudyContext,
    val inactivityMillis: Long,
    val alertness: AlertnessCue = AlertnessCue.UNAVAILABLE,
    val headPose: HeadPoseCue = HeadPoseCue.UNAVAILABLE,
    val cameraSampleAgeMillis: Long = Long.MAX_VALUE,
    val nowMillis: Long,
    val lastInterventionMillis: Long = Long.MIN_VALUE
)

data class GuardianAssessment(
    val decision: GuardianDecision,
    /** Heuristic score, not a medical probability. */
    val drowsinessScore: Int,
    val reasons: List<String>
)

object StudyGuardianEngine {
    const val CAMERA_CHECK_AFTER_IDLE_MS = 12 * 60 * 1000L
    const val CAMERA_SAMPLE_MAX_AGE_MS = 90 * 1000L
    const val INTERVENTION_COOLDOWN_MS = 8 * 60 * 1000L

    fun assess(s: GuardianSignals): GuardianAssessment {
        if (!s.sessionEnabled) return result(GuardianDecision.NO_ACTION, 0, "Study Guardian is off")
        if (s.studyContext != StudyContext.ACTIVE_LECTURE) {
            return result(GuardianDecision.NO_ACTION, 0, "Not in an identified lecture context")
        }
        val idle = s.inactivityMillis.coerceAtLeast(0)
        val stale = s.cameraSampleAgeMillis > CAMERA_SAMPLE_MAX_AGE_MS
        if (idle < CAMERA_CHECK_AFTER_IDLE_MS && stale) {
            return result(GuardianDecision.NO_ACTION, 0, "Lecture inactivity alone is not evidence of sleep")
        }

        var score = 0
        val reasons = mutableListOf<String>()
        when (s.alertness) {
            AlertnessCue.POSSIBLY_DROWSY -> { score += 25; reasons += "Possible drowsiness cue" }
            AlertnessCue.STRONGLY_DROWSY -> { score += 45; reasons += "Repeated strong drowsiness cues" }
            AlertnessCue.ALERT -> { score -= 20; reasons += "Alertness cues present" }
            AlertnessCue.UNAVAILABLE -> Unit
        }
        when (s.headPose) {
            HeadPoseCue.HEAD_DROOP -> { score += 25; reasons += "Head lowered" }
            HeadPoseCue.LYING_OR_RECLINED -> { score += 35; reasons += "Reclined posture detected" }
            HeadPoseCue.NORMAL -> { score -= 15; reasons += "Upright posture" }
            HeadPoseCue.UNAVAILABLE -> Unit
        }
        if (idle >= CAMERA_CHECK_AFTER_IDLE_MS) {
            score += 10
            reasons += "No interaction for 12 minutes; used only as a check trigger"
        }
        val bounded = score.coerceIn(0, 100)
        val cooldown = s.lastInterventionMillis != Long.MIN_VALUE &&
            s.nowMillis >= s.lastInterventionMillis &&
            s.nowMillis - s.lastInterventionMillis < INTERVENTION_COOLDOWN_MS
        if (stale && idle >= CAMERA_CHECK_AFTER_IDLE_MS) {
            return GuardianAssessment(GuardianDecision.RUN_CAMERA_CHECK, bounded,
                reasons + "Request one visible, user-enabled camera check")
        }
        if (cooldown) return GuardianAssessment(GuardianDecision.NO_ACTION, bounded, reasons + "Intervention cooldown")
        return if (bounded >= 55) GuardianAssessment(GuardianDecision.GENTLE_CHECK_IN, bounded, reasons)
        else GuardianAssessment(GuardianDecision.NO_ACTION, bounded, reasons.ifEmpty { listOf("Insufficient evidence") })
    }

    private fun result(decision: GuardianDecision, score: Int, reason: String) =
        GuardianAssessment(decision, score, listOf(reason))
}
