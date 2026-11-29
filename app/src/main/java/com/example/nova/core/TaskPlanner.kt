package com.example.nova.core

import com.example.nova.CommandParser
import com.example.nova.Cmd
import java.util.UUID

/** Conservative planner for explicit multi-action utterances. Unsupported segments reject the entire plan. */
object TaskPlanner {
    fun plan(raw: String): TaskPlan? {
        val parts = raw.trim().split(Regex("\\s+(?:then|and then|after that)\\s+", RegexOption.IGNORE_CASE))
            .map { it.trim().trimEnd('.', ',') }.filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val steps = parts.mapIndexed { index, part ->
            val cmd = CommandParser.parse(part)
            val step = when (cmd) {
                is Cmd.OpenApp -> TaskStep("step${index + 1}", "app.launch", mapOf("app" to cmd.name))
                is Cmd.Torch -> TaskStep("step${index + 1}", "system.torch", mapOf("on" to cmd.on.toString()))
                is Cmd.Volume -> TaskStep("step${index + 1}", "system.volume", mapOf("direction" to when (cmd.dir) { 1 -> "up"; -1 -> "down"; else -> "mute" }))
                Cmd.Battery -> TaskStep("step${index + 1}", "system.battery")
                else -> return null
            }
            step
        }
        return TaskPlan(UUID.randomUUID().toString(), raw, steps)
    }
}
