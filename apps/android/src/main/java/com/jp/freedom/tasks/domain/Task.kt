package com.jp.freedom.tasks.domain

enum class TaskStatus { OPEN, COMPLETED }

data class Task(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val status: TaskStatus = TaskStatus.OPEN,
    val archived: Boolean = false,
    val focusAreaId: String? = null,
)

enum class TaskSaveResult { Saved, InvalidTitle, InvalidFocusArea, AlreadyExists, TaskInUse }

enum class TaskMutationResult { Saved, InvalidTitle, InvalidFocusArea, NotFound, TaskInUse }
