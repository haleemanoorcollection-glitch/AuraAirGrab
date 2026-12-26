package com.aura.airgrab.util

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import kotlin.math.hypot

enum class HandState { OPEN, CLOSED, UNKNOWN }
enum class GestureEvent { GRAB, DROP, NONE }

/**
 * Looks at the 21 hand landmarks MediaPipe returns every frame and decides whether
 * the hand is open or closed, then raises GRAB when it goes open -> closed and
 * DROP when it goes closed -> open. This is intentionally simple (distance of
 * fingertips from the palm center) rather than a trained classifier, which keeps
 * it fast enough to run on-device every frame.
 */
class GestureAnalyzer {

    private var lastState: HandState = HandState.UNKNOWN

    fun classify(landmarks: List<NormalizedLandmark>): HandState {
        if (landmarks.size < 21) return HandState.UNKNOWN

        val wrist = landmarks[0]
        val fingerTips = listOf(landmarks[8], landmarks[12], landmarks[16], landmarks[20])
        val fingerMcp = listOf(landmarks[5], landmarks[9], landmarks[13], landmarks[17])

        // Average distance of fingertip from its own knuckle, normalized by palm size.
        val palmSize = dist(wrist.x(), wrist.y(), landmarks[9].x(), landmarks[9].y())
        if (palmSize <= 0f) return HandState.UNKNOWN

        var extendedCount = 0
        for (i in fingerTips.indices) {
            val tip = fingerTips[i]
            val mcp = fingerMcp[i]
            val tipToWrist = dist(tip.x(), tip.y(), wrist.x(), wrist.y())
            val mcpToWrist = dist(mcp.x(), mcp.y(), wrist.x(), wrist.y())
            if (tipToWrist > mcpToWrist * 1.15f) extendedCount++
        }

        return if (extendedCount >= 3) HandState.OPEN else HandState.CLOSED
    }

    /** Feed the latest frame's hand state in; get back GRAB / DROP / NONE. */
    fun update(landmarks: List<NormalizedLandmark>?): GestureEvent {
        val newState = if (landmarks == null) HandState.UNKNOWN else classify(landmarks)
        val event = when {
            lastState == HandState.OPEN && newState == HandState.CLOSED -> GestureEvent.GRAB
            lastState == HandState.CLOSED && newState == HandState.OPEN -> GestureEvent.DROP
            else -> GestureEvent.NONE
        }
        if (newState != HandState.UNKNOWN) lastState = newState
        return event
    }

    private fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float =
        hypot((x1 - x2).toDouble(), (y1 - y2).toDouble()).toFloat()
}
