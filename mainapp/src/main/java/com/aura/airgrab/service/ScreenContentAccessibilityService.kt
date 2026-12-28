package com.aura.airgrab.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Reads whatever text is currently visible on screen (in whichever app the user
 * has open) so the main app can attach it to a grab signal. Only text is read;
 * nothing is stored beyond the single latest snapshot, and nothing leaves the
 * device except when a grab gesture actually fires.
 *
 * Kept deliberately lightweight: Android will silently disable an
 * accessibility service it decides is using too much CPU, which is what was
 * happening when every single event walked the whole screen's node tree.
 * Now: typed/selected text is read directly off the event (cheap), and a
 * full screen scan only happens on an app/window switch, throttled to once
 * per second, capped at a few hundred nodes.
 */
class ScreenContentAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var latestScreenText: String = ""
            private set

        @Volatile private var instance: ScreenContentAccessibilityService? = null

        /** Asks the live accessibility service to grab a screenshot and hand
         * back a compressed, base64-encoded JPEG. Only works on Android 11+
         * (the official takeScreenshot API); calls back with null otherwise
         * or if no service is currently connected. */
        fun requestScreenshot(callback: (String?) -> Unit) {
            val svc = instance
            if (svc == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
                callback(null)
                return
            }
            svc.takeScreenshot(
                android.view.Display.DEFAULT_DISPLAY,
                svc.mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        try {
                            val hardwareBitmap = android.graphics.Bitmap.wrapHardwareBuffer(
                                result.hardwareBuffer, result.colorSpace
                            )
                            result.hardwareBuffer.close()
                            if (hardwareBitmap == null) {
                                callback(null)
                                return
                            }
                            val software = hardwareBitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                            val scale = 480f / software.width
                            val resized = if (scale < 1f) {
                                android.graphics.Bitmap.createScaledBitmap(
                                    software, 480, (software.height * scale).toInt(), true
                                )
                            } else software

                            val out = java.io.ByteArrayOutputStream()
                            resized.compress(android.graphics.Bitmap.CompressFormat.JPEG, 55, out)
                            val base64 = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
                            callback(base64)
                        } catch (e: Exception) {
                            callback(null)
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        callback(null)
                    }
                }
            )
        }
    }

    private var lastFullScanAt = 0L
    private val fullScanCooldownMs = 1000L
    private val maxNodesPerScan = 400

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo?.apply {
            eventTypes = AccessibilityEvent.TYPES_ALL_MASK
            flags = flags or
                android.accessibilityservice.AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
                android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            notificationTimeout = 50
        }
        latestScreenText = "(connected, waiting for a screen...)"
        instance = this
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED -> {
                // Cheapest, most reliable signal: the event itself carries the
                // current text of the field the user is typing/selecting in.
                val text = event.text?.joinToString(" ")?.trim()
                if (!text.isNullOrBlank()) {
                    latestScreenText = text.take(2000)
                }
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> {
                maybeFullScan()
            }
        }
    }

    private fun maybeFullScan() {
        val now = System.currentTimeMillis()
        if (now - lastFullScanAt < fullScanCooldownMs) return
        lastFullScanAt = now

        val root = rootInActiveWindow ?: return
        val builder = StringBuilder()
        val counter = intArrayOf(0)
        collectText(root, builder, counter)
        if (builder.isNotBlank()) {
            latestScreenText = builder.toString().trim().take(2000)
        }
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: StringBuilder, counter: IntArray) {
        if (node == null || counter[0] >= maxNodesPerScan) return
        counter[0]++
        node.text?.let { if (it.isNotBlank()) out.append(it).append(" ") }
        for (i in 0 until node.childCount) {
            if (counter[0] >= maxNodesPerScan) break
            collectText(node.getChild(i), out, counter)
        }
    }

    override fun onInterrupt() { /* no-op */ }
}
