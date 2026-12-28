package com.aura.airgrab.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.aura.airgrab.R
import com.aura.airgrab.util.FirestoreRepo
import com.aura.airgrab.util.GestureAnalyzer
import com.aura.airgrab.util.GestureEvent
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.Executors

/**
 * Runs the whole time the feature is "on". Keeps the front camera open at a low
 * frame rate, runs every frame through MediaPipe's Hand Landmarker, and when a
 * grab is detected, pulls the latest on-screen text (see
 * ScreenContentAccessibilityService) and writes it as a signal to Firestore.
 */
class GrabDetectionService : LifecycleService() {

    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val analyzer = GestureAnalyzer()
    private var handLandmarker: HandLandmarker? = null
    private var cameraProvider: ProcessCameraProvider? = null

    private val deviceId by lazy {
        Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "main-device"
    }

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
        setupHandLandmarker()
        startCamera()
    }

    private fun setupHandLandmarker() {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("hand_landmarker.task")
            .build()
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setNumHands(1)
            .setMinHandDetectionConfidence(0.7f)
            .setMinHandPresenceConfidence(0.7f)
            .setMinTrackingConfidence(0.7f)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setResultListener(::onHandResult)
            .setErrorListener { }
            .build()
        handLandmarker = HandLandmarker.createFromOptions(this, options)
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            cameraProvider = providerFuture.get()
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(cameraExecutor) { imageProxy -> processFrame(imageProxy) }

            val selector = CameraSelector.DEFAULT_FRONT_CAMERA
            cameraProvider?.unbindAll()
            cameraProvider?.bindToLifecycle(this, selector, analysis)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun processFrame(imageProxy: ImageProxy) {
        try {
            val bitmap = imageProxy.toBitmap()
            val mpImage = BitmapImageBuilder(bitmap).build()
            handLandmarker?.detectAsync(mpImage, imageProxy.imageInfo.timestamp)
        } catch (_: Exception) {
            // Skip malformed frames; next frame will arrive shortly.
        } finally {
            imageProxy.close()
        }
    }

    private fun onHandResult(result: HandLandmarkerResult, input: com.google.mediapipe.framework.image.MPImage) {
        val landmarks = result.landmarks().firstOrNull()
        val event = analyzer.update(landmarks)
        if (event == GestureEvent.GRAB) {
            val text = ScreenContentAccessibilityService.latestScreenText
            val usableText = text.takeIf { it.isNotBlank() && !it.startsWith("(connected") }

            if (usableText != null) {
                sendSignal(contentType = "text", content = usableText)
            } else {
                ScreenContentAccessibilityService.requestScreenshot { base64 ->
                    mainHandler.post {
                        if (base64 != null) {
                            sendSignal(contentType = "image_base64", content = base64)
                        } else {
                            toast("No text and screenshot wasn't available (needs Android 11+)")
                        }
                    }
                }
            }
        }
    }

    private fun sendSignal(contentType: String, content: String) {
        FirestoreRepo.sendGrabSignal(
            contentType = contentType,
            content = content,
            senderId = deviceId
        ).addOnSuccessListener {
            mainHandler.post {
                vibrate()
                toast("Grab sent")
            }
        }.addOnFailureListener { e ->
            mainHandler.post { toast("Grab failed: ${e.message}") }
        }
    }

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun toast(msg: String) {
        android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun vibrate() {
        val vibrator = getSystemService(android.os.Vibrator::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(android.os.VibrationEffect.createOneShot(120, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun buildNotification(): android.app.Notification {
        val channelId = "aura_grab_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId, "Aura air grab", NotificationManager.IMPORTANCE_MIN
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Aura is listening for air grab")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraProvider?.unbindAll()
        handLandmarker?.close()
        cameraExecutor.shutdown()
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    companion object {
        private const val NOTIFICATION_ID = 101
    }
}
