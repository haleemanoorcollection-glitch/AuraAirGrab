package com.aura.airgrab.util

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

/**
 * Thin wrapper around Firestore. The whole system runs on two collections:
 *  - "receivers": one document per sub-app device, written when that device registers.
 *  - "signals":   a single rolling document "latest" that the main app overwrites
 *                 every time a grab gesture fires. Every receiver listens to this
 *                 one document in real time (no Cloud Functions needed).
 */
object FirestoreRepo {

    private val db by lazy { FirebaseFirestore.getInstance() }

    fun registerReceiver(deviceName: String, deviceId: String) {
        val data = mapOf(
            "deviceName" to deviceName,
            "deviceId" to deviceId,
            "registeredAt" to System.currentTimeMillis()
        )
        db.collection("receivers").document(deviceId).set(data, SetOptions.merge())
    }

    fun sendGrabSignal(contentType: String, content: String, senderId: String): com.google.android.gms.tasks.Task<Void> {
        val data = mapOf(
            "contentType" to contentType, // "text" or "image_base64"
            "content" to content,
            "senderId" to senderId,
            "timestamp" to System.currentTimeMillis()
        )
        return db.collection("signals").document("latest").set(data)
    }
}
