package com.aura.airgrab.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Reads whatever text is currently visible on screen (in whichever app the user
 * has open) so the main app can attach it to a grab signal. Only text is read;
 * nothing is stored beyond the single latest snapshot, and nothing leaves the
 * device except when a grab gesture actually fires.
 */
class ScreenContentAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var latestScreenText: String = ""
            private set
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val root = rootInActiveWindow ?: return
        val builder = StringBuilder()
        collectText(root, builder)
        if (builder.isNotBlank()) {
            latestScreenText = builder.toString().trim().take(2000)
        }
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: StringBuilder) {
        if (node == null) return
        node.text?.let { if (it.isNotBlank()) out.append(it).append(" ") }
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), out)
        }
    }

    override fun onInterrupt() { /* no-op */ }
}
