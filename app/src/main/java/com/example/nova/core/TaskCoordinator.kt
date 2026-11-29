package com.example.nova.core

/** Serial task state coordinator backed by an explicit capability registry. */
class TaskCoordinator(private val registry: CapabilityRegistry) {
    /** Convenience constructor preserves compatibility with the Phase 1 baseline. */
    constructor(executors: Map<String, CapabilityExecutor>) : this(CapabilityRegistry(executors.values)) {
        require(executors.keys == registry.ids()) { "Executor map keys must match capability IDs." }
    }

    private var progress: TaskProgress? = null

    @Synchronized fun current(): TaskProgress? = progress

    @Synchronized fun begin(plan: TaskPlan): TaskProgress {
        require(plan.steps.isNotEmpty()) { "A task plan must contain at least one step." }
        require(plan.steps.map { it.id }.distinct().size == plan.steps.size) { "Step IDs must be unique." }
        progress = TaskProgress(plan = plan, state = TaskState.RUNNING)
        return progress!!
    }

    @Synchronized fun markWaiting(detail: String, state: TaskState = TaskState.WAITING_FOR_USER): TaskProgress {
        require(state == TaskState.WAITING_FOR_USER || state == TaskState.WAITING_FOR_PERMISSION)
        progress = progress?.copy(state = state, detail = detail) ?: error("No task active")
        return progress!!
    }

    @Synchronized fun markStep(stepId: String, result: CapabilityResult): TaskProgress {
        val p = progress ?: error("No task active")
        val step = p.plan.steps.firstOrNull { it.id == stepId } ?: error("Unknown step")
        if (!result.success) {
            progress = p.copy(state = if (result.needsUserAction) TaskState.WAITING_FOR_USER else TaskState.FAILED,
                currentStepId = step.id, detail = result.message)
        } else {
            val done = p.completedStepIds + step.id
            val allDone = p.plan.steps.all { it.id in done }
            progress = p.copy(state = if (allDone) TaskState.SUCCEEDED else TaskState.RUNNING,
                completedStepIds = done, currentStepId = if (allDone) null else step.id, detail = result.message)
        }
        return progress!!
    }

    fun executorFor(capabilityId: String): CapabilityExecutor? = registry.executorFor(capabilityId)
    fun availableCapabilities(): List<CapabilityInfo> = registry.snapshot()

    @Synchronized fun cancel(): TaskProgress? {
        progress = progress?.copy(state = TaskState.CANCELLED, detail = "Cancelled by user")
        return progress
    }
}
