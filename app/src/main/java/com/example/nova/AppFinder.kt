package com.example.nova

import android.content.Context
import android.content.Intent

data class AppInfo(val label: String, val pkg: String)

/** Every app with a launcher icon on this phone, matched by sound-alike name. */
class AppFinder(private val ctx: Context) {
    @Volatile private var apps: List<AppInfo> = emptyList()

    fun refresh() {
        val pm = ctx.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = pm.queryIntentActivities(main, 0)
            .map { AppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
    }

    fun rank(spoken: String): List<Pair<AppInfo, Double>> {
        if (apps.isEmpty()) refresh()
        return apps.map { it to Fuzzy.score(spoken, it.label) }
            .filter { it.second >= 0.5 }
            .sortedByDescending { it.second }
            .take(3)
    }
}
