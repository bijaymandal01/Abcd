package com.example.nova.core

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings

/** Small Android system actions exposed through Nova's capability interface. */
class TorchCapability(private val context: Context) : CapabilityExecutor {
    override fun describe(): CapabilityInfo {
        val manager = context.getSystemService(CameraManager::class.java)
        val hasFlash = try { manager.cameraIdList.any { manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } } catch (_: Exception) { false }
        return CapabilityInfo("system.torch", "Flashlight", hasFlash, notes = if (hasFlash) null else "This device has no available flash.")
    }
    override suspend fun execute(arguments: Map<String, String>): CapabilityResult {
        val value = arguments["on"]?.toBooleanStrictOrNull() ?: return CapabilityResult(false, "Expected 'on' to be true or false.")
        return try {
            val manager = context.getSystemService(CameraManager::class.java)
            val id = manager.cameraIdList.firstOrNull { manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                ?: return CapabilityResult(false, "No flashlight is available.")
            manager.setTorchMode(id, value)
            CapabilityResult(true, "Flashlight ${if (value) "on" else "off"}.")
        } catch (e: Exception) { CapabilityResult(false, e.message ?: "Flashlight action failed.") }
    }
}

class VolumeCapability(private val context: Context) : CapabilityExecutor {
    override fun describe() = CapabilityInfo("system.volume", "Media volume", true)
    override suspend fun execute(arguments: Map<String, String>): CapabilityResult {
        val direction = arguments["direction"] ?: return CapabilityResult(false, "Missing direction (up, down, mute).")
        return try {
            val audio = context.getSystemService(AudioManager::class.java)
            when (direction.lowercase()) {
                "up" -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                "down" -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                "mute" -> if (Build.VERSION.SDK_INT >= 23) audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0) else audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                else -> return CapabilityResult(false, "Unknown volume direction.")
            }
            CapabilityResult(true, "Media volume adjusted: $direction.")
        } catch (e: Exception) { CapabilityResult(false, e.message ?: "Volume action failed.") }
    }
}

class BatteryCapability(private val context: Context) : CapabilityExecutor {
    override fun describe() = CapabilityInfo("system.battery", "Battery status", true)
    override suspend fun execute(arguments: Map<String, String>): CapabilityResult {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level < 0 || scale <= 0) return CapabilityResult(false, "Battery status unavailable.")
        return CapabilityResult(true, "Battery is at ${level * 100 / scale} percent.")
    }
}

class AlarmCapability(private val context: Context) : CapabilityExecutor {
    override fun describe() = CapabilityInfo("system.alarm", "Alarm", true)
    override suspend fun execute(arguments: Map<String, String>): CapabilityResult {
        val hour = arguments["hour"]?.toIntOrNull() ?: return CapabilityResult(false, "Missing hour.")
        val minute = arguments["minute"]?.toIntOrNull() ?: return CapabilityResult(false, "Missing minute.")
        if (hour !in 0..23 || minute !in 0..59) return CapabilityResult(false, "Invalid alarm time.")
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, minute).putExtra(AlarmClock.EXTRA_SKIP_UI, true).putExtra(AlarmClock.EXTRA_MESSAGE, "Nova alarm")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            CapabilityResult(true, "Alarm request sent to the clock app.")
        } catch (e: Exception) { CapabilityResult(false, e.message ?: "Could not set alarm.") }
    }
}

class TimerCapability(private val context: Context) : CapabilityExecutor {
    override fun describe() = CapabilityInfo("system.timer", "Timer", true)
    override suspend fun execute(arguments: Map<String, String>): CapabilityResult {
        val seconds = arguments["seconds"]?.toIntOrNull() ?: return CapabilityResult(false, "Missing timer duration.")
        if (seconds !in 1..86400) return CapabilityResult(false, "Timer duration must be between 1 second and 24 hours.")
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true).putExtra(AlarmClock.EXTRA_MESSAGE, "Nova timer")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            CapabilityResult(true, "Timer request sent to the clock app.")
        } catch (e: Exception) { CapabilityResult(false, e.message ?: "Could not set timer.") }
    }
}

class SettingsPanelCapability(private val context: Context) : CapabilityExecutor {
    override fun describe() = CapabilityInfo("system.settings_panel", "Settings panels", true, notes = "Some controls open Android settings rather than changing a restricted system toggle directly.")
    override suspend fun execute(arguments: Map<String, String>): CapabilityResult {
        val setting = arguments["setting"]?.lowercase() ?: return CapabilityResult(false, "Missing setting name.")
        val action = when (setting) {
            "wifi" -> if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            CapabilityResult(true, "Opened $setting settings.")
        } catch (e: Exception) { CapabilityResult(false, e.message ?: "Could not open settings.") }
    }
}
