package com.example.nova.core

/** A task Nova can execute. Keep plans data-only so execution is testable and resumable. */
enum class TaskState { CREATED, WAITING_FOR_PERMISSION, WAITING_FOR_USER, RUNNING, PAUSED, SUCCEEDED, FAILED, CANCELLED }

data class TaskStep(
    val id: String,
    val capability: String,
    val arguments: Map<String, String> = emptyMap(),
    val requiresConfirmation: Boolean = false
)

data class TaskPlan(
    val id: String,
    val description: String,
    val steps: List<TaskStep>,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class TaskProgress(
    val plan: TaskPlan,
    val state: TaskState = TaskState.CREATED,
    val completedStepIds: Set<String> = emptySet(),
    val currentStepId: String? = null,
    val detail: String? = null
)
