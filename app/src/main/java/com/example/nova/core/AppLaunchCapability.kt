package com.example.nova.core

import android.content.Context
import android.content.Intent
import com.example.nova.AppFinder

/** Launches an installed app by spoken/display name using Android's launcher intents. */
class AppLaunchCapability(context: Context) : CapabilityExecutor {
    private val appFinder = AppFinder(context.applicationContext)
    private val context = context.applicationContext

    override fun describe() = CapabilityInfo(
        id = "app.launch",
        displayName = "Launch application",
        available = true,
        notes = "Launches apps that expose an Android launcher activity."
    )

    override suspend fun execute(arguments: Map<String, String>): CapabilityResult {
        val requested = arguments["app"]?.trim().orEmpty()
        if (requested.isBlank()) return CapabilityResult(false, "Tell me which app to open.")

        appFinder.refresh()
        val matches = appFinder.rank(requested)
        if (matches.isEmpty()) return CapabilityResult(false, "I couldn't find an installed app matching '$requested'.")

        val (best, score) = matches.first()
        val secondScore = matches.getOrNull(1)?.second ?: 0.0
        if (score < 0.72 || (secondScore >= 0.68 && score - secondScore < 0.08)) {
            val options = matches.take(3).joinToString(", ") { it.first.label }
            return CapabilityResult(false, "The app name is ambiguous. Possible matches: $options", needsUserAction = true)
        }

        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(best.pkg)
                ?: return CapabilityResult(false, "${best.label} doesn't provide a launchable activity.")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            CapabilityResult(true, "Opening ${best.label}.")
        } catch (e: Exception) {
            CapabilityResult(false, "Couldn't open ${best.label}: ${e.message ?: "launch failed"}")
        }
    }
}
