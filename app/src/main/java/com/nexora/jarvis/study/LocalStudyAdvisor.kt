package com.nexora.jarvis.study

/** Deterministic, read-only recommendation over a verified Hold Fast snapshot. */
data class StudyTask(val title: String, val priority: String, val dueYmd: Int)
data class StudyRecommendation(val title: String, val reason: String)

object LocalStudyAdvisor {
    fun recommend(tasks: List<StudyTask>): StudyRecommendation? {
        val candidate = tasks.asSequence()
            .filter { it.title.isNotBlank() }
            .sortedWith(compareByDescending<StudyTask> { priorityRank(it.priority) }
                .thenBy { if (it.dueYmd > 0) it.dueYmd else Int.MAX_VALUE }
                .thenBy { it.title.lowercase() })
            .firstOrNull() ?: return null
        val reason = buildList {
            if (candidate.priority.equals("high", ignoreCase = true)) add("high priority")
            if (candidate.dueYmd > 0) add("deadline " + candidate.dueYmd)
        }.joinToString(", ").ifBlank { "first open mission in the verified snapshot" }
        return StudyRecommendation(candidate.title.trim(), reason)
    }

    private fun priorityRank(value: String): Int = when (value.lowercase()) {
        "high" -> 3
        "normal" -> 2
        "low" -> 1
        else -> 0
    }
}
