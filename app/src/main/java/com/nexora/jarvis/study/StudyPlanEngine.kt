package com.nexora.jarvis.study

import java.security.MessageDigest
import java.util.UUID

sealed interface JarvisAction {
    data class ScheduleReminder(val title: String, val delayMinutes: Long) : JarvisAction
}

data class StudyPlanStep(val id: String = UUID.randomUUID().toString(), val action: JarvisAction)
data class StudyPlan(val id: String = UUID.randomUUID().toString(), val title: String, val steps: List<StudyPlanStep>)

enum class PlanExecutionStatus { COMPLETED, REJECTED, INVALID_PLAN, FAILED }

data class PlanExecutionResult(
    val status: PlanExecutionStatus,
    val completedSteps: Int,
    val failedStep: Int? = null,
    val message: String
)

fun interface JarvisActionExecutor {
    fun execute(action: JarvisAction): Boolean
}

/**
 * Local, typed, allow-listed action planner. No model output is executable:
 * the UI must show a preview and pass explicit approval for the exact plan digest.
 */
object StudyPlanEngine {
    const val MAX_STEPS = 5
    const val MAX_TITLE_CHARS = 100

    fun parseReminderPlan(title: String, lines: String): StudyPlan? {
        val cleanTitle = title.trim().take(MAX_TITLE_CHARS)
        if (cleanTitle.isBlank()) return null
        val rows = lines.lineSequence().map(String::trim).filter(String::isNotBlank).toList()
        if (rows.isEmpty() || rows.size > MAX_STEPS) return null
        val steps = rows.map { row ->
            val separator = row.indexOf('|')
            if (separator <= 0 || separator == row.lastIndex) return null
            val delay = row.substring(0, separator).trim().toLongOrNull() ?: return null
            val reminderTitle = row.substring(separator + 1).trim().take(MAX_TITLE_CHARS)
            if (delay !in 1L..10080L || reminderTitle.isBlank()) return null
            StudyPlanStep(action = JarvisAction.ScheduleReminder(reminderTitle, delay))
        }
        return StudyPlan(title = cleanTitle, steps = steps)
    }

    fun approvalDigest(plan: StudyPlan): String {
        val canonical = buildString {
            append(plan.id).append('|').append(plan.title.trim())
            plan.steps.forEach { step ->
                when (val action = step.action) {
                    is JarvisAction.ScheduleReminder -> append('|').append(step.id)
                        .append("|SCHEDULE|").append(action.delayMinutes).append('|').append(action.title.trim())
                }
            }
        }
        val bytes = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun execute(
        plan: StudyPlan,
        approvedDigest: String?,
        executor: JarvisActionExecutor
    ): PlanExecutionResult {
        if (plan.title.isBlank() || plan.steps.isEmpty() || plan.steps.size > MAX_STEPS ||
            plan.steps.any { step ->
                when (val action = step.action) {
                    is JarvisAction.ScheduleReminder -> action.title.isBlank() ||
                        action.title.length > MAX_TITLE_CHARS || action.delayMinutes !in 1L..10080L
                }
            }) return PlanExecutionResult(PlanExecutionStatus.INVALID_PLAN, 0, message = "Plan validation failed.")
        val expected = approvalDigest(plan)
        if (approvedDigest == null || !MessageDigest.isEqual(
                expected.toByteArray(Charsets.US_ASCII),
                approvedDigest.toByteArray(Charsets.US_ASCII)
            )) return PlanExecutionResult(PlanExecutionStatus.REJECTED, 0, message = "Explicit approval for this exact plan is required.")
        var completed = 0
        plan.steps.forEachIndexed { index, step ->
            if (!runCatching { executor.execute(step.action) }.getOrDefault(false)) {
                return PlanExecutionResult(
                    PlanExecutionStatus.FAILED, completed, index,
                    "Execution stopped at step ${index + 1}; earlier completed steps were not rolled back."
                )
            }
            completed++
        }
        return PlanExecutionResult(PlanExecutionStatus.COMPLETED, completed, message = "All approved plan steps were accepted.")
    }
}
