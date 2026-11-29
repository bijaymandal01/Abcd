package com.example.nova.core

/** Capabilities are registered by the platform modules and queried before execution. */
data class CapabilityInfo(
    val id: String,
    val displayName: String,
    val available: Boolean,
    val requiresPermission: Boolean = false,
    val notes: String? = null
)

interface CapabilityExecutor {
    fun describe(): CapabilityInfo
    /** Return a result only after the action has been attempted; implementations must not claim success prematurely. */
    suspend fun execute(arguments: Map<String, String>): CapabilityResult
}

data class CapabilityResult(val success: Boolean, val message: String, val needsUserAction: Boolean = false)
