package com.example.nova

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
        fun btn(label: String, onClick: () -> Unit) {
            root.addView(Button(this).apply { text = label; setOnClickListener { onClick() } })
        }

        root.addView(TextView(this).apply {
            textSize = 18f
            text = "Nova Offline\nFully offline voice assistant. Say \"Hey Nova\", wait for the beep, then speak.\n" +
                "Try: open camera, open <any app>, set alarm for 7 30 am, timer for ten minutes, " +
                "call <name>, message <name> saying <text>, play <song>, flashlight on, volume up, what time is it."
        })
        root.addView(TextView(this).apply {
            text = if (assets.list("model").isNullOrEmpty())
                "Speech model: MISSING (see README: put Vosk model in assets/model)" else "Speech model: found"
        })

        btn("1. Grant permissions") {
            requestPermissions(arrayOf(
                Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE, Manifest.permission.POST_NOTIFICATIONS
            ), 1)
        }
        btn("2. Enable Accessibility (recommended)") {
            AlertDialog.Builder(this)
                .setTitle("Accessibility permission")
                .setMessage("Nova uses Android's Accessibility service to start apps while it listens in the background, " +
                    "and to tap Send in WhatsApp or the first YouTube result after you confirm by voice. " +
                    "Accessibility can read visible screen content and perform actions when enabled. Online features use Internet only after task-specific confirmation. " +
                    "You can turn it off anytime in Settings.")
                .setPositiveButton("I agree") { _, _ -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .setNegativeButton("Cancel", null).show()
        }
        btn("3. Battery: set Nova to Unrestricted") {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        btn("4. Start assistant") {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                Toast.makeText(this, "Grant permissions first", Toast.LENGTH_SHORT).show()
            else {
                startForegroundService(Intent(this, AssistantService::class.java))
                Toast.makeText(this, "Starting... say \"Hey Nova\" when it says ready", Toast.LENGTH_LONG).show()
            }
        }
        btn("Stop assistant") { stopService(Intent(this, AssistantService::class.java)) }

        val box = EditText(this).apply {
            hint = "Or type a command to test (e.g. open duolingo)"
            imeOptions = EditorInfo.IME_ACTION_SEND
            setSingleLine()
        }
        root.addView(box)
        btn("Run typed command") {
            val svc = AssistantService.instance
            if (svc == null) Toast.makeText(this, "Start the assistant first", Toast.LENGTH_SHORT).show()
            else { svc.handleText(box.text.toString()); box.setText("") }
        }
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
