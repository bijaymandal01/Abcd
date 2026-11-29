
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

    private val defaultCountryCode = "91"

    // Launch activities through the accessibility service when available.
    private fun launch(i: Intent): Boolean = try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        (AssistantAccessibilityService.instance ?: ctx).startActivity(i)
        true
    } catch (e: Exception) {
        false
    }

    private fun category(c: String) =
        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, c)

    /** Opens built-in apps by their Android role. */
    fun openDefault(name: String): Boolean {
        val intent: Intent = when (Fuzzy.collapse(name)) {
            "camera", "cam" ->
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)

            "clock", "alarmclock" ->
                Intent(AlarmClock.ACTION_SHOW_ALARMS)

            "settings", "setting" ->
                Intent(Settings.ACTION_SETTINGS)

            "phone", "dialer", "dialpad" ->
                Intent(Intent.ACTION_DIAL)

            "contacts", "contact" ->
                category(Intent.CATEGORY_APP_CONTACTS)

            "messages", "message", "sms", "messaging" ->
                category(Intent.CATEGORY_APP_MESSAGING)

            "browser", "internet", "web" ->
                category(Intent.CATEGORY_APP_BROWSER)

            "gallery", "photos", "pictures" ->
                category(Intent.CATEGORY_APP_GALLERY)

            "calculator", "calc" ->
                category(Intent.CATEGORY_APP_CALCULATOR)

            "calendar" ->
                category(Intent.CATEGORY_APP_CALENDAR)

            "music" ->
                category(Intent.CATEGORY_APP_MUSIC)

            "email", "mail" ->
                category(Intent.CATEGORY_APP_EMAIL)

            "maps", "map" ->
                category(Intent.CATEGORY_APP_MAPS)

            else -> return false
        }

        return launch(intent)
    }

    fun openPackage(pkg: String): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
            ?: return false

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

    fun showAlarms(): Boolean =
        launch(Intent(AlarmClock.ACTION_SHOW_ALARMS))

    fun call(number: String): Boolean {
        val granted = ctx.checkSelfPermission(
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        return launch(
            Intent(
                if (granted) Intent.ACTION_CALL else Intent.ACTION_DIAL,
                Uri.parse("tel:" + Uri.encode(number))
            )
        )
    }

    fun contacts(): List<Contact> {
        val out = mutableListOf<Contact>()

        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null,
            null,
            null
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                val number = c.getString(1) ?: continue
                out.add(Contact(name, number))
            }
        }

        return out.distinctBy {
            it.name.trim().lowercase() + "|" +
                it.number.filter(Char::isDigit)
        }
    }

    /**
     * Opens a regular WhatsApp chat with a prefilled message.
     *
     * This function DOES NOT press Send.
     * The user can review the recipient and message inside WhatsApp.
     *
     * Supports Indian 10-digit mobile numbers and 91-prefixed
     * 12-digit numbers.
     */
    fun whatsapp(number: String, text: String): Boolean {

        if (text.isBlank()) return false

        var digits = number.filter(Char::isDigit)

        digits = when {
            digits.length == 10 ->
                defaultCountryCode + digits

            digits.length == 12 && digits.startsWith("91") ->
                digits

            else -> return false
        }

        // Prevent identical attempts within 60 seconds.
        val fingerprint = digits + "|" + text.trim()

        val prefs = ctx.getSharedPreferences(
            "nova_message_guard",
            Context.MODE_PRIVATE
        )

        val previous = prefs.getString("fingerprint", null)
        val previousAt = prefs.getLong("attempt_at", 0L)

        if (
            previous == fingerprint &&
            System.currentTimeMillis() - previousAt < 60_000L
        ) {
            return false
        }

        // Construct WhatsApp's prefilled chat URL.
        val uri = Uri.Builder()
            .scheme("https")
            .authority("wa.me")
            .appendPath(digits)
            .appendQueryParameter("text", text)
            .build()

        // Target regular WhatsApp.
        val intent = Intent(
            Intent.ACTION_VIEW,
            uri
        ).setPackage("com.whatsapp")

        // Open the chat. Do not automatically tap Send.
        val opened = launch(intent)

        if (!opened) return false

        // Save duplicate guard only after launch succeeds.
        prefs.edit()
            .putString("fingerprint", fingerprint)
            .putLong("attempt_at", System.currentTimeMillis())
            .apply()

        return true
    }

    fun youtube(query: String) {
        val uri = Uri.parse(
            "https://www.youtube.com/results?search_query=${Uri.encode(query)}"
        )

        if (
            !launch(
                Intent(
                    Intent.ACTION_VIEW,
                    uri
                ).setPackage("com.google.android.youtube")
            )
        ) {
            launch(Intent(Intent.ACTION_VIEW, uri))
        }

        AssistantAccessibilityService.instance?.clickFirstVideo()
    }

    fun search(q: String): Boolean =
        launch(
            Intent(Intent.ACTION_WEB_SEARCH)
                .putExtra(SearchManager.QUERY, q)
        )

    fun navigate(place: String): Boolean =
        launch(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("google.navigation:q=" + Uri.encode(place))
            )
        ) || launch(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("geo:0,0?q=" + Uri.encode(place))
            )
        )

    fun torch(on: Boolean): Boolean {
        return try {
            val cm = ctx.getSystemService(CameraManager::class.java)

            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false

            cm.setTorchMode(id, on)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun volume(dir: Int) {
        val am = ctx.getSystemService(AudioManager::class.java)

        val flag = when (dir) {
            1 -> AudioManager.ADJUST_RAISE
            -1 -> AudioManager.ADJUST_LOWER
            else -> AudioManager.ADJUST_MUTE
        }

        repeat(if (dir == 0) 1 else 2) {
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                flag,
                AudioManager.FLAG_SHOW_UI
            )
        }
    }

    fun battery(): Int {
        val i = ctx.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )

        val level = i?.getIntExtra(
            BatteryManager.EXTRA_LEVEL,
            -1
        ) ?: -1

        val scale = i?.getIntExtra(
            BatteryManager.EXTRA_SCALE,
            -1
        ) ?: -1

        return if (level >= 0 && scale > 0) {
            level * 100 / scale
        } else {
            -1
        }
    }

    /** Opens Android settings screens. */
    fun openSettings(which: String): Boolean = launch(
        Intent(
            when (which) {
                "wifi" ->
                    if (Build.VERSION.SDK_INT >= 29)
                        Settings.Panel.ACTION_WIFI
                    else
                        Settings.ACTION_WIFI_SETTINGS

                "bluetooth" ->
                    Settings.ACTION_BLUETOOTH_SETTINGS

                "airplane" ->
                    Settings.ACTION_AIRPLANE_MODE_SETTINGS

                "hotspot" ->
                    Settings.ACTION_WIRELESS_SETTINGS

                "location" ->
                    Settings.ACTION_LOCATION_SOURCE_SETTINGS

                "display" ->
                    Settings.ACTION_DISPLAY_SETTINGS

                else ->
                    Settings.ACTION_SETTINGS
            }
        )
    )
}
