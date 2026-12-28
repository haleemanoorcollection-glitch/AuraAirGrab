package com.aura.airgrab.receiver.service

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.aura.airgrab.receiver.util.GestureAnalyzer
import com.aura.airgrab.receiver.util.GestureEvent
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.Executors

/**
 * Owns the 10-second "is anyone dropping their hand in front of this phone"
 * window. Shows one small white dot (so the system never looks like it is
 * hiding anything) plus whatever the system's own camera indicator adds on
 * top of that. If the drop gesture is seen in time, the content view replaces
 * the dot; otherwise everything is torn down silently.
 */
class OverlayManager(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val analyzer = GestureAnalyzer()

    private var dotView: View? = null
    private var handLandmarker: HandLandmarker? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var countDownTimer: CountDownTimer? = null
    private var active = false

    fun showIncomingSignal(contentType: String, content: String, onMatched: (String, String) -> Unit) {
        if (active) return
        active = true
        analyzer.reset()
        addDotView()
        startCameraWindow(contentType, content, onMatched)

        countDownTimer = object : CountDownTimer(WINDOW_MS, WINDOW_MS) {
            override fun onTick(millisUntilFinished: Long) {}
            override fun onFinish() {
                teardown()
            }
        }.start()
    }

    private fun addDotView() {
        val size = (10 * context.resources.displayMetrics.density).toInt()
        val dot = View(context).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(android.graphics.Color.WHITE)
            }
        }
        val container = FrameLayout(context).apply { addView(dot, FrameLayout.LayoutParams(size, size)) }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        val params = WindowManager.LayoutParams(
            size, size, overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 24
        }

        windowManager.addView(container, params)
        dotView = container
    }

    private fun startCameraWindow(contentType: String, content: String, onMatched: (String, String) -> Unit) {
        val baseOptions = BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build()
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setNumHands(1)
            .setMinHandDetectionConfidence(0.7f)
            .setMinHandPresenceConfidence(0.7f)
            .setMinTrackingConfidence(0.7f)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setResultListener { result: HandLandmarkerResult, _: MPImage ->
                val landmarks = result.landmarks().firstOrNull()
                if (analyzer.update(landmarks) == GestureEvent.DROP) {
                    mainHandler.post {
                        onMatched(contentType, content)
                        teardown()
                    }
                }
            }
            .setErrorListener { }
            .build()
        handLandmarker = HandLandmarker.createFromOptions(context, options)

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            cameraProvider = providerFuture.get()
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(cameraExecutor) { proxy: ImageProxy ->
                try {
                    val bitmap = proxy.toBitmap()
                    handLandmarker?.detectAsync(BitmapImageBuilder(bitmap).build(), proxy.imageInfo.timestamp)
                } catch (_: Exception) {
                } finally {
                    proxy.close()
                }
            }
            cameraProvider?.unbindAll()
            cameraProvider?.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
        }, ContextCompat.getMainExecutor(context))
    }

    private fun teardown() {
        if (!active) return
        active = false
        countDownTimer?.cancel()
        cameraProvider?.unbindAll()
        handLandmarker?.close()
        dotView?.let { runCatching { windowManager.removeView(it) } }
        dotView = null
    }

    companion object {
        private const val WINDOW_MS = 10_000L
    }
}
