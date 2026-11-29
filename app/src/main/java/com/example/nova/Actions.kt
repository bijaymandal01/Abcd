package com.example.nova

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings

data class Contact(val name: String, val number: String)

class Actions(private val ctx: Context) {

    private val defaultCountryCode = "91"   // used for 10-digit numbers in WhatsApp links

    // The accessibility service may start activities from the background; our own context may not.
    private fun launch(i: Intent): Boolean = try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        (AssistantAccessibilityService.instance ?: ctx).startActivity(i)
        true
    } catch (e: Exception) { false }

    private fun category(c: String) = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, c)

    /** Built-in apps by role, so "open camera/calendar/calculator" always hits the phone's default. */
    fun openDefault(name: String): Boolean {
        val intent: Intent = when (Fuzzy.collapse(name)) {
            "camera", "cam" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "clock", "alarmclock" -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            "settings", "setting" -> Intent(Settings.ACTION_SETTINGS)
            "phone", "dialer", "dialpad" -> Intent(Intent.ACTION_DIAL)
            "contacts", "contact" -> category(Intent.CATEGORY_APP_CONTACTS)
            "messages", "message", "sms", "messaging" -> category(Intent.CATEGORY_APP_MESSAGING)
            "browser", "internet", "web" -> category(Intent.CATEGORY_APP_BROWSER)
            "gallery", "photos", "pictures" -> category(Intent.CATEGORY_APP_GALLERY)
            "calculator", "calc" -> category(Intent.CATEGORY_APP_CALCULATOR)
            "calendar" -> category(Intent.CATEGORY_APP_CALENDAR)
            "music" -> category(Intent.CATEGORY_APP_MUSIC)
            "email", "mail" -> category(Intent.CATEGORY_APP_EMAIL)
            "maps", "map" -> category(Intent.CATEGORY_APP_MAPS)
            else -> return false
        }
        return launch(intent)
    }

    fun openPackage(pkg: String): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return launch(i)
    }

    fun setAlarm(h24: Int, m: Int): Boolean = launch(
        Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h24)
            .putExtra(AlarmClock.EXTRA_MINUTES, m)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Nova alarm")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
    )

    fun setTimer(seconds: Int): Boolean = launch(
        Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Nova timer")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
    )

    fun showAlarms(): Boolean = launch(Intent(AlarmClock.ACTION_SHOW_ALARMS))

    fun call(number: String): Boolean {
        val granted = ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        return launch(Intent(if (granted) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
    }

    fun contacts(): List<Contact> {
        val out = mutableListOf<Contact>()
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val n = c.getString(0) ?: continue
                val p = c.getString(1) ?: continue
                out.add(Contact(n, p))
            }
        }
        return out.distinctBy { it.name.trim().lowercase() + "|" + it.number.filter(Char::isDigit) }
    }

    /** Opens the chat with the text filled in. Returns true if Accessibility will tap Send. */
    fun whatsapp(number: String, text: String): Boolean {
        // Local duplicate-attempt guard: identical recipient+message within 60 seconds is not retried.
        val digits = number.filter(Char::isDigit)
        val fingerprint = digits + "|" + text.trim()
        val prefs = ctx.getSharedPreferences("nova_message_guard", Context.MODE_PRIVATE)
        val previous = prefs.getString("fingerprint", null)
        val previousAt = prefs.getLong("attempt_at", 0L)
        if (previous == fingerprint && System.currentTimeMillis() - previousAt < 60_000L) return false
        prefs.edit().putString("fingerprint", fingerprint).putLong("attempt_at", System.currentTimeMillis()).apply()
        var d = number.filter(Char::isDigit)
        if (d.length == 10) d = defaultCountryCode + d
        val uri = Uri.parse("https://wa.me/$d?text=${Uri.encode(text)}")
        if (!launch(Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp"))) launch(Intent(Intent.ACTION_VIEW, uri))
        val svc = AssistantAccessibilityService.instance ?: return false
        svc.clickSendButton(text)
        return true
    }

    fun youtube(query: String) {
        val uri = Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
        if (!launch(Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.youtube"))) launch(Intent(Intent.ACTION_VIEW, uri))
        AssistantAccessibilityService.instance?.clickFirstVideo()
    }

    fun search(q: String) = launch(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q))

    fun navigate(place: String): Boolean =
        launch(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(place)))) ||
            launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place))))

    fun torch(on: Boolean): Boolean {
        try {
            val cm = ctx.getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            cm.setTorchMode(id, on)
            return true
        } catch (e: Exception) { return false }
    }

    fun volume(dir: Int) {
        val am = ctx.getSystemService(AudioManager::class.java)
        val flag = when (dir) { 1 -> AudioManager.ADJUST_RAISE; -1 -> AudioManager.ADJUST_LOWER; else -> AudioManager.ADJUST_MUTE }
        repeat(if (dir == 0) 1 else 2) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, flag, AudioManager.FLAG_SHOW_UI) }
    }

    fun battery(): Int {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val l = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val s = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (l >= 0 && s > 0) l * 100 / s else -1
    }

    /** Android doesn't let apps flip these switches, so open the right screen instead. */
    fun openSettings(which: String): Boolean = launch(
        Intent(
            when (which) {
                "wifi" -> if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
                "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
                "hotspot" -> Settings.ACTION_WIRELESS_SETTINGS
                "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
                "display" -> Settings.ACTION_DISPLAY_SETTINGS
                else -> Settings.ACTION_SETTINGS
            }
        )
    )
}
