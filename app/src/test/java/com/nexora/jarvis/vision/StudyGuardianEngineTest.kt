package com.nexora.jarvis.vision

import org.junit.Assert.assertEquals
import org.junit.Test

class StudyGuardianEngineTest {
    @Test fun inactivityAloneOnlyRequestsCheckAndNeverLabelsDrowsiness() {
        val a = StudyGuardianEngine.assess(GuardianSignals(true, StudyContext.ACTIVE_LECTURE,
            20 * 60 * 1000L, nowMillis = 20 * 60 * 1000L))
        assertEquals(GuardianDecision.RUN_CAMERA_CHECK, a.decision)
        assertEquals(10, a.drowsinessScore)
    }

    @Test fun alertAndNormalPosturePreventIntervention() {
        val a = StudyGuardianEngine.assess(GuardianSignals(true, StudyContext.ACTIVE_LECTURE,
            15 * 60 * 1000L, AlertnessCue.ALERT, HeadPoseCue.NORMAL, 1_000,
            15 * 60 * 1000L))
        assertEquals(GuardianDecision.NO_ACTION, a.decision)
    }

    @Test fun multipleStrongCuesTriggerGentleCheckIn() {
        val a = StudyGuardianEngine.assess(GuardianSignals(true, StudyContext.ACTIVE_LECTURE,
            15 * 60 * 1000L, AlertnessCue.STRONGLY_DROWSY, HeadPoseCue.HEAD_DROOP,
            1_000, 15 * 60 * 1000L))
        assertEquals(GuardianDecision.GENTLE_CHECK_IN, a.decision)
    }

    @Test fun disabledSessionNeverRequestsCamera() {
        val a = StudyGuardianEngine.assess(GuardianSignals(false, StudyContext.ACTIVE_LECTURE,
            30 * 60 * 1000L, nowMillis = 30 * 60 * 1000L))
        assertEquals(GuardianDecision.NO_ACTION, a.decision)
    }

    @Test fun nonLectureAppsAreIgnored() {
        val a = StudyGuardianEngine.assess(GuardianSignals(true, StudyContext.OTHER_APP,
            30 * 60 * 1000L, nowMillis = 30 * 60 * 1000L))
        assertEquals(GuardianDecision.NO_ACTION, a.decision)
    }
}
