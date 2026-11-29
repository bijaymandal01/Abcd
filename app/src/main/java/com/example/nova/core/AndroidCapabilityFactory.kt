package com.example.nova.core

import android.content.Context

/** Creates Nova's registered Android capability catalog. */
object AndroidCapabilityFactory {
    fun createRegistry(context: Context): CapabilityRegistry {
        val app = context.applicationContext
        return CapabilityRegistry(listOf(
            AppLaunchCapability(app),
            TorchCapability(app),
            VolumeCapability(app),
            BatteryCapability(app),
            AlarmCapability(app),
            TimerCapability(app),
            SettingsPanelCapability(app)
        ))
    }
}
