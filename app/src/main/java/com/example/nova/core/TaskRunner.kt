package com.example.nova.core

/** Executes plans sequentially. Only registered capabilities can be invoked. */
class TaskRunner(
    private val coordinator: TaskCoordinator,
    private val askConfirmation: suspend (TaskStep) -> Boolean
) {
    suspend fun run(plan: TaskPlan): TaskProgress {
        coordinator.begin(plan)

        for (step in plan.steps) {
            val executor = coordinator.executorFor(step.capability)
            if (executor == null) {
                return coordinator.markStep(step.id, CapabilityResult(false, "Capability '${step.capability}' is not registered."))
            }

            val info = executor.describe()
            if (!info.available) {
                return coordinator.markStep(step.id, CapabilityResult(false, info.notes ?: "${info.displayName} is unavailable."))
            }

            if (step.requiresConfirmation) {
                coordinator.markWaiting("Confirmation required for: ${step.id}")
                if (!askConfirmation(step)) {
                    return coordinator.cancel() ?: error("Task state unavailable")
                }
            }

            if (info.requiresPermission) {
                coordinator.markWaiting(info.notes ?: "Permission required for ${info.displayName}", TaskState.WAITING_FOR_PERMISSION)
            }

            try {
                val result = executor.execute(step.arguments)
                val updated = coordinator.markStep(step.id, result)
                if (!result.success) return updated
            } catch (e: Exception) {
                return coordinator.markStep(step.id, CapabilityResult(false, e.message ?: "Action failed."))
            }
        }

        return coordinator.current() ?: error("Task state unavailable")
    }
}
