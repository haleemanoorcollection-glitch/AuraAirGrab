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
        android.widget.Toast.makeText(this, "Aura receiver is now listening", android.widget.Toast.LENGTH_SHORT).show()
        registration = db.collection("signals").document("latest")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.widget.Toast.makeText(
                        this, "Firestore error: ${error.message}", android.widget.Toast.LENGTH_LONG
                    ).show()
                    return@addSnapshotListener
                }
                val data = snapshot?.data ?: return@addSnapshotListener
                val timestamp = (data["timestamp"] as? Long) ?: return@addSnapshotListener
                if (timestamp <= lastSeenTimestamp) return@addSnapshotListener
                lastSeenTimestamp = timestamp

                val content = (data["content"] as? String).orEmpty()
                val contentType = (data["contentType"] as? String) ?: "text"
                if (content.isNotBlank()) {
                    confirmSignalReceived()
                    overlayManager?.showIncomingSignal(contentType, content) { type, receivedContent ->
                        ReceivedContentStore.latest = receivedContent
                        handleReceivedContent(type, receivedContent)
                    }
                }
            }
    }

    private fun handleReceivedContent(contentType: String, content: String) {
        if (contentType == "image_base64") {
            saveBase64Image(content)
        } else {
            val clipboard = getSystemService(android.content.ClipboardManager::class.java)
            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Aura air grab", content))
            android.widget.Toast.makeText(
                this, "Text received and copied to clipboard", android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun saveBase64Image(base64: String) {
        try {
            val bytes = android.util.Base64.decode(base64, android.util.Base64.NO_WRAP)
            val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalStateException("couldn't decode image")

            val fileName = "aura_${System.currentTimeMillis()}.jpg"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Aura")
                }
                val uri = contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                uri?.let { contentResolver.openOutputStream(it)?.use { out -> bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out) } }
            } else {
                val dir = java.io.File(
                    android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES),
                    "Aura"
                )
                if (!dir.exists()) dir.mkdirs()
                val file = java.io.File(dir, fileName)
                java.io.FileOutputStream(file).use { out -> bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out) }
                android.media.MediaScannerConnection.scanFile(this, arrayOf(file.absolutePath), arrayOf("image/jpeg"), null)
            }
            android.widget.Toast.makeText(
                this, "Image received, saved to Pictures/Aura", android.widget.Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            android.widget.Toast.makeText(
                this, "Image received but couldn't be saved: ${e.message}", android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    /** Fires the instant a signal arrives from Firestore, regardless of whether
     * the drop gesture is ever matched. This is the quickest way to tell
     * whether the problem is "signal never arrived" vs "gesture never matched". */
    private fun confirmSignalReceived() {
        android.widget.Toast.makeText(this, "Signal received, show drop gesture", android.widget.Toast.LENGTH_LONG).show()
        val vibrator = getSystemService(android.os.Vibrator::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(android.os.VibrationEffect.createOneShot(200, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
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
