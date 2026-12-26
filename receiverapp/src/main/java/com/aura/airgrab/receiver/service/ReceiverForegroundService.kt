package com.aura.airgrab.receiver.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

/**
 * Stays alive in the background and keeps exactly one Firestore listener open
 * on signals/latest. Every time the main app writes a new grab, this fires,
 * and (as long as this device was not the sender) opens the 10-second overlay
 * window on this phone.
 */
class ReceiverForegroundService : LifecycleService() {

    private var registration: ListenerRegistration? = null
    private var overlayManager: OverlayManager? = null
    private var lastSeenTimestamp: Long = 0L

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
        overlayManager = OverlayManager(this, this)
        listenForSignals()
    }

    private fun listenForSignals() {
        val db = FirebaseFirestore.getInstance()
        registration = db.collection("signals").document("latest")
            .addSnapshotListener { snapshot, _ ->
                val data = snapshot?.data ?: return@addSnapshotListener
                val timestamp = (data["timestamp"] as? Long) ?: return@addSnapshotListener
                if (timestamp <= lastSeenTimestamp) return@addSnapshotListener
                lastSeenTimestamp = timestamp

                val content = (data["content"] as? String).orEmpty()
                if (content.isNotBlank()) {
                    overlayManager?.showIncomingSignal(content) { receivedContent ->
                        ReceivedContentStore.latest = receivedContent
                    }
                }
            }
    }

    private fun buildNotification(): android.app.Notification {
        val channelId = "aura_receiver_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId, "Aura receiver", NotificationManager.IMPORTANCE_MIN
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Aura is ready to receive")
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        registration?.remove()
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    companion object {
        private const val NOTIFICATION_ID = 201
    }
}

object ReceivedContentStore {
    @Volatile var latest: String = ""
}
