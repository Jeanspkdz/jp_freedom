package com.jp.freedom.data.mocks

import com.jp.freedom.domain.SessionOutcome
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudyTimerSession
import com.jp.freedom.tasks.domain.Task
import com.jp.freedom.tasks.domain.TaskMutationResult
import com.jp.freedom.tasks.domain.TaskSaveResult
import com.jp.freedom.tasks.domain.TaskStatus
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** In-memory sample data for local UI previews. Never used by release builds. */
object MockFocusData {
    /** Preview onboarding categories; real user selections still take precedence. */
    fun focusAreas(): List<FocusArea> = listOf(
        FocusArea("mock-focus-english", "English"),
        FocusArea("mock-focus-coding", "Coding"),
    )

    private val lock = Any()
    private val mutableTasks = mutableListOf(
        Task("mock-algebra", "Review algebra practice", "Work through the quadratic equations set."),
        Task("mock-reading", "Read chapter 5", "Take notes on the main arguments and examples."),
        Task("mock-lab", "Prepare chemistry lab report", "Finish the observations table and explain the reaction results."),
        Task("mock-essay", "Draft history essay", "Write a first draft about trade routes in the early modern period; check the source citations before editing."),
        Task("mock-vocabulary", "Spanish vocabulary", "", TaskStatus.OPEN),
        Task("mock-review", "Review lecture notes", "Consolidate notes from Monday's lecture."),
        Task("mock-project", "Build portfolio project", "Finish the responsive layout, review keyboard navigation, and document the final decisions."),
        Task("mock-flashcards", "Biology flashcards", "Create cards for cell structure and genetics."),
        Task("mock-physics", "Solve physics problem set", "Questions 2, 4, 7, and 9."),
        Task("mock-research", "Compare primary sources", "", TaskStatus.COMPLETED),
        Task("mock-outline", "Outline final presentation", "Organize the sections and verify the timing.", TaskStatus.COMPLETED),
        Task("mock-practice", "Practice French listening", "Replay the interview and note unfamiliar phrases.", TaskStatus.COMPLETED),
        Task("mock-summary", "Summarize article on memory", "", TaskStatus.COMPLETED),
        Task("mock-archive-one", "Set up semester folders", "Completed setup and filing.", archived = true),
        Task("mock-archive-two", "Read introductory chapter", "A longer archived note: this task was part of the initial reading plan and is retained for its linked study history.", archived = true),
        Task("mock-zero", "Quick review", "No time recorded yet."),
    ).map { task ->
        task.copy(focusAreaId = if (task.id == "mock-project") "mock-focus-coding" else "mock-focus-english")
    }.toMutableList()

    private val mockSessions = listOf(
        session("mock-session-01", "mock-algebra", "Review algebra practice", 0, 9, 30, 35, 31, "Completed the first half of the practice set."),
        session("mock-session-02", "mock-reading", "Read chapter 5", 0, 11, 0, 25, 25, "Marked three passages to revisit."),
        session("mock-session-03", "mock-project", "Build portfolio project", 1, 16, 15, 50, 42, "Adjusted the navigation and checked narrow screens."),
        session("mock-session-04", "mock-essay", "Draft history essay", 2, 14, 0, 40, 40, "Drafted the introduction and first section."),
        session("mock-session-05", "mock-vocabulary", "Spanish vocabulary", 3, 10, 30, 20, 18, "Practiced irregular verbs."),
        session("mock-session-06", "mock-lab", "Prepare chemistry lab report", 4, 15, 0, 45, 38, "Finished the table; interpretation still needs work."),
        session("mock-session-07", "mock-reading", "Read chapter 5", 5, 8, 45, 30, 30, ""),
        session("mock-session-08", "mock-research", "Compare primary sources", 6, 13, 0, 35, 35, "Added the comparison to the outline."),
        session("mock-session-09", "mock-outline", "Outline final presentation", 7, 17, 0, 25, 23, "Reordered the examples."),
        session("mock-session-10", "mock-flashcards", "Biology flashcards", 8, 9, 0, 30, 30, "Reviewed 24 cards."),
        session("mock-session-11", "mock-summary", "Summarize article on memory", 9, 12, 15, 50, 46, "Added a concise summary of the experimental methods."),
        session("mock-session-12", "mock-physics", "Solve physics problem set", 10, 11, 30, 40, 40, "Question 7 took longer than expected."),
        session("mock-session-13", null, "", 11, 14, 0, 30, 0, "Unassigned session with zero recorded minutes."),
        session("mock-session-14", "mock-archive-one", "Set up semester folders", 12, 10, 0, 15, 15, ""),
        session("mock-session-15", "mock-practice", "Practice French listening", 13, 18, 0, 60, 54, "Long listening practice with a break in the middle."),
        session("mock-session-16", "mock-project", "Build portfolio project", 14, 15, 30, 45, 45, "Finished the first implementation pass."),
    )

    /** An explicit empty-state fixture for previewing task screens with no content. */
    val emptyTaskListExample: List<Task> = emptyList()

    fun tasks(): List<Task> = synchronized(lock) { mutableTasks.toList() }

    fun studySessions(): List<StudyTimerSession> = mockSessions

    fun saveTask(task: Task, areas: List<FocusArea> = focusAreas()): TaskSaveResult = synchronized(lock) {
        val title = task.title.trim()
        if (title.isBlank()) return@synchronized TaskSaveResult.InvalidTitle
        if (areas.none { it.id == task.focusAreaId }) return@synchronized TaskSaveResult.InvalidFocusArea
        if (mutableTasks.any { it.title.equals(title, ignoreCase = true) }) return@synchronized TaskSaveResult.AlreadyExists
        mutableTasks += task.copy(title = title, description = task.description.trim(), status = TaskStatus.OPEN, archived = false)
        TaskSaveResult.Saved
    }

    fun updateTask(task: Task, areas: List<FocusArea> = focusAreas()): TaskMutationResult = synchronized(lock) {
        val title = task.title.trim()
        if (title.isBlank()) return@synchronized TaskMutationResult.InvalidTitle
        val index = mutableTasks.indexOfFirst { it.id == task.id }
        if (index < 0) return@synchronized TaskMutationResult.NotFound
        if (areas.none { it.id == task.focusAreaId }) return@synchronized TaskMutationResult.InvalidFocusArea
        if (mutableTasks.withIndex().any { (otherIndex, existing) -> otherIndex != index && existing.title.equals(title, ignoreCase = true) }) {
            return@synchronized TaskMutationResult.InvalidTitle
        }
        mutableTasks[index] = task.copy(title = title, description = task.description.trim())
        TaskMutationResult.Saved
    }

    private fun session(
        id: String,
        taskId: String?,
        taskName: String,
        daysAgo: Long,
        hour: Int,
        minute: Int,
        plannedMinutes: Long,
        actualMinutes: Long,
        note: String,
    ): StudyTimerSession {
        val start = LocalDate.now().minusDays(daysAgo).atTime(LocalTime.of(hour, minute))
            .atZone(ZoneId.systemDefault()).toInstant()
        return StudyTimerSession(
            id = id,
            taskName = taskName,
            taskId = taskId,
            durationMillis = Duration.ofMinutes(plannedMinutes).toMillis(),
            startedAt = start,
            endedAt = start.plus(Duration.ofMinutes(actualMinutes)),
            actualMillis = Duration.ofMinutes(actualMinutes).toMillis(),
            state = StudySessionState.REVIEWED,
            outcome = if (actualMinutes >= plannedMinutes) SessionOutcome.FINISHED else SessionOutcome.NOT_FINISHED,
            note = note,
        )
    }
}
