package com.jp.freedom.tasks.domain

enum class TaskStatus { OPEN, COMPLETED }

data class Task(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val status: TaskStatus = TaskStatus.OPEN,
    val archived: Boolean = false,
)

enum class TaskSaveResult { Saved, InvalidTitle, AlreadyExists, TaskInUse }

enum class TaskMutationResult { Saved, InvalidTitle, NotFound, TaskInUse }
