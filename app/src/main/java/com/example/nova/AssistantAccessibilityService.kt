package com.example.nova

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Two jobs, both optional extras: lets Nova start apps from the background on newer Android,
 * and taps WhatsApp's Send / YouTube's first result after the user confirmed by voice.
 */
class AssistantAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: AssistantAccessibilityService? = null
    }

    private val h = Handler(Looper.getMainLooper())

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    private fun clickWhen(attempts: Int = 24, delayMs: Long = 500, finder: (AccessibilityNodeInfo) -> AccessibilityNodeInfo?) {
        var n = 0
        val task = object : Runnable {
            override fun run() {
                val target = rootInActiveWindow?.let(finder)
                if (target != null && clickNode(target)) return
                if (++n < attempts) h.postDelayed(this, delayMs)
            }
        }
        h.postDelayed(task, 1500)
    }

    /** Only tap Send when the visible composer contains the exact draft Nova prepared. */
    fun clickSendButton(expectedDraft: String) = clickWhen { root ->
        val draftVisible = find(root) { node ->
            node.isEditable && node.text?.toString()?.trim() == expectedDraft.trim()
        } != null
        if (!draftVisible) return@clickWhen null
        root.findAccessibilityNodeInfosByViewId("com.whatsapp:id/send").firstOrNull()
            ?: root.findAccessibilityNodeInfosByText("Send").firstOrNull()
    }

    fun clickFirstVideo() = clickWhen { root ->
        find(root) { it.contentDescription?.contains("play video", ignoreCase = true) == true }
    }

    private fun clickNode(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null) {
            if (n.isClickable) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            n = n.parent
        }
        return false
    }

    private fun find(node: AccessibilityNodeInfo?, pred: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node == null) return null
        if (pred(node)) return node
        for (i in 0 until node.childCount) find(node.getChild(i), pred)?.let { return it }
        return null
    }
}
