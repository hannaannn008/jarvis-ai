package com.nexora.jarvis.study

import org.junit.Assert.*
import org.junit.Test

class StudyPlanEngineTest {
    @Test fun parsesBoundedReminderPlan() {
        val plan = StudyPlanEngine.parseReminderPlan(
            "Tomorrow revision",
            "15|Revise electrochemistry\n60|Solve 2024 PYQs"
        )
        assertNotNull(plan)
        assertEquals(2, plan!!.steps.size)
    }

    @Test fun rejectsInvalidAndOversizedPlans() {
        assertNull(StudyPlanEngine.parseReminderPlan("Plan", "0|Invalid"))
        assertNull(StudyPlanEngine.parseReminderPlan("Plan", "20|Valid\n".repeat(6)))
        assertNull(StudyPlanEngine.parseReminderPlan("", "20|Valid"))
    }

    @Test fun refusesExecutionWithoutApproval() {
        val plan = StudyPlanEngine.parseReminderPlan("Plan", "10|Revise")!!
        var calls = 0
        val result = StudyPlanEngine.execute(plan, null) { calls++; true }
        assertEquals(PlanExecutionStatus.REJECTED, result.status)
        assertEquals(0, calls)
    }

    @Test fun approvalIsBoundToExactPlan() {
        val plan = StudyPlanEngine.parseReminderPlan("Plan", "10|Revise")!!
        val digest = StudyPlanEngine.approvalDigest(plan)
        val altered = plan.copy(title = "Altered")
        var calls = 0
        val result = StudyPlanEngine.execute(altered, digest) { calls++; true }
        assertEquals(PlanExecutionStatus.REJECTED, result.status)
        assertEquals(0, calls)
    }

    @Test fun stopsAfterFirstFailedStep() {
        val plan = StudyPlanEngine.parseReminderPlan("Plan", "10|First\n20|Second\n30|Third")!!
        var calls = 0
        val result = StudyPlanEngine.execute(plan, StudyPlanEngine.approvalDigest(plan)) {
            calls++
            calls == 1
        }
        assertEquals(PlanExecutionStatus.FAILED, result.status)
        assertEquals(1, result.completedSteps)
        assertEquals(1, result.failedStep)
        assertEquals(2, calls)
    }

    @Test fun executesOnlyAfterExactApproval() {
        val plan = StudyPlanEngine.parseReminderPlan("Plan", "10|First\n20|Second")!!
        var calls = 0
        val result = StudyPlanEngine.execute(plan, StudyPlanEngine.approvalDigest(plan)) {
            calls++
            true
        }
        assertEquals(PlanExecutionStatus.COMPLETED, result.status)
        assertEquals(2, result.completedSteps)
        assertEquals(2, calls)
    }
}
