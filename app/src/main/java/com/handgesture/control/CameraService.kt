package com.handgesture.control

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Foreground service: watches the front camera, finds your hand with MediaPipe,
 * and sends recognised gestures to the accessibility service.
 */
class CameraService : LifecycleService() {

    companion object {
        const val ACTION_STOP = "com.handgesture.control.STOP"
        private const val CHANNEL_ID = "hand_gesture"
        private const val NOTIF_ID = 1
        private const val TAG = "HandGesture"

        @Volatile
        var running = false
    }

    private val main = Handler(Looper.getMainLooper())
    private var executor: ExecutorService? = null

    @Volatile
    private var landmarker: HandLandmarker? = null

    @Volatile
    private var stopped = false
    private var analysis: ImageAnalysis? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var orientation: OrientationEventListener? = null
    private var lastText = ""
    private var lastNotifAt = 0L

    private val engine = GestureEngine(object : GestureActions {
        override fun swipe(dirX: Int, dirY: Int) {
            GestureAccessibilityService.instance?.swipe(dirX, dirY)
        }

        override fun zoom(zoomIn: Boolean) {
            GestureAccessibilityService.instance?.zoom(zoomIn)
        }

        override fun pan(dxFrac: Float, dyFrac: Float) {
            GestureAccessibilityService.instance?.pan(dxFrac, dyFrac)
        }

        override fun back() {
            GestureAccessibilityService.instance?.back()
        }

        override fun home() {
            GestureAccessibilityService.instance?.home()
        }

        override fun recents() {
            GestureAccessibilityService.instance?.recents()
        }

        override fun lockScreen() {
            GestureAccessibilityService.instance?.lockScreen()
        }
    })

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            CHANNEL_ID, "Hand gesture control", NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        executor = Executors.newSingleThreadExecutor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Must always be called after startForegroundService().
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification("Starting..."),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        )
        if (!running) {
            running = true
            executor?.execute { loadModelAndStart() }
        }
        return START_NOT_STICKY
    }

    private fun loadModelAndStart() {
        setStatus("Preparing hand model (first run downloads ~8 MB)...", true)
        val file = ModelProvider.ensureModel(this)
        if (file == null) {
            setStatus("Could not get hand model. Connect to internet and start again.", true)
            main.postDelayed({ stopSelf() }, 5000)
            return
        }
        try {
            val bytes = file.readBytes()
            val buffer = ByteBuffer.allocateDirect(bytes.size)
            buffer.put(bytes)
            buffer.rewind()
            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(buffer).build())
                .setRunningMode(RunningMode.IMAGE)
                .setNumHands(1)
                .setMinHandDetectionConfidence(0.6f)
                .setMinHandPresenceConfidence(0.6f)
                .setMinTrackingConfidence(0.5f)
                .build()
            landmarker = HandLandmarker.createFromOptions(applicationContext, options)
        } catch (e: Exception) {
            Log.e(TAG, "model error", e)
            setStatus("Model error: ${e.message}", true)
            main.postDelayed({ stopSelf() }, 5000)
            return
        }
        main.post { if (!stopped) bindCamera() }
    }

    private fun bindCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider
                val ia = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                ia.setAnalyzer(executor!!) { proxy -> analyze(proxy) }
                analysis = ia
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, ia)
                startOrientation()
                setStatus("Ready - show your hand to the front camera", true)
            } catch (e: Exception) {
                Log.e(TAG, "camera error", e)
                setStatus("Camera error: ${e.message}", true)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /** Keeps the analysed image upright when you turn the phone sideways. */
    private fun startOrientation() {
        val l = object : OrientationEventListener(this) {
            override fun onOrientationChanged(o: Int) {
                if (o == ORIENTATION_UNKNOWN) return
                val rot = when (o) {
                    in 45..134 -> Surface.ROTATION_270
                    in 135..224 -> Surface.ROTATION_180
                    in 225..314 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
                analysis?.targetRotation = rot
            }
        }
        if (l.canDetectOrientation()) l.enable()
        orientation = l
    }

    private fun analyze(proxy: ImageProxy) {
        try {
            val lm = landmarker
            if (lm == null || stopped) return

            var bmp = proxy.toBitmap()
            val rot = proxy.imageInfo.rotationDegrees
            if (rot != 0) {
                val m = Matrix()
                m.postRotate(rot.toFloat())
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, false)
            }

            val result = lm.detect(BitmapImageBuilder(bmp).build())
            val now = SystemClock.uptimeMillis()
            val hands = result.landmarks()
            if (hands.isEmpty()) {
                engine.update(null, now)
                setStatus("No hand seen")
                return
            }

            val w = bmp.width.toFloat()
            val h = bmp.height.toFloat()
            // Mirror x so that moving your hand to YOUR right counts as "right".
            val pts = hands[0].map { Pt((1f - it.x()) * w, it.y() * h) }
            val sample = HandPose.sample(pts, w, h)
            engine.update(sample, now)
            setStatus("${sample.pose.name.lowercase()}  |  ${engine.status}")
        } catch (e: Exception) {
            Log.e(TAG, "analyze error", e)
        } finally {
            proxy.close()
        }
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, CameraService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_hand)
            .setContentTitle("Hand gesture control")
            .setContentText(text)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun setStatus(text: String, force: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        if (!force && (text == lastText || now - lastNotifAt < 500)) return
        lastText = text
        lastNotifAt = now
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
    }

    override fun onDestroy() {
        stopped = true
        running = false
        orientation?.disable()
        try {
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
        }
        executor?.execute {
            landmarker?.close()
            landmarker = null
        }
        executor?.shutdown()
        super.onDestroy()
    }
}
