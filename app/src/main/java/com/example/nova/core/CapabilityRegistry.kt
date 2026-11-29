package com.example.nova.core

/**
 * Central catalog of actions Nova is allowed to execute.
 * Registration is explicit: an AI planner cannot invoke an unregistered action.
 */
class CapabilityRegistry(initial: Iterable<CapabilityExecutor> = emptyList()) {
    private val executors = LinkedHashMap<String, CapabilityExecutor>()

    init { initial.forEach(::register) }

    @Synchronized
    fun register(executor: CapabilityExecutor) {
        val info = executor.describe()
        require(info.id.isNotBlank()) { "Capability ID cannot be blank." }
        require(info.id.matches(Regex("[a-z][a-z0-9_.-]*"))) { "Invalid capability ID: ${info.id}" }
        require(info.displayName.isNotBlank()) { "Capability name cannot be blank." }
        require(!executors.containsKey(info.id)) { "Capability '${info.id}' is already registered." }
        executors[info.id] = executor
    }

    @Synchronized
    fun unregister(id: String): Boolean = executors.remove(id) != null

    @Synchronized
    fun executorFor(id: String): CapabilityExecutor? = executors[id]

    /** Refresh availability and permission notes by querying each executor's current description. */
    @Synchronized
    fun snapshot(): List<CapabilityInfo> = executors.values.map { it.describe() }

    @Synchronized
    fun find(id: String): CapabilityInfo? = executors[id]?.describe()

    @Synchronized
    fun contains(id: String): Boolean = executors.containsKey(id)

    @Synchronized
    fun ids(): Set<String> = executors.keys.toSet()
}
