package com.nexora.jarvis.vision

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * User-started, visible camera foreground service.
 * Camera is opened only for a short check after 12 minutes without a YouTube USER_INTERACTION event.
 * Frames are analysed on-device and discarded; no image/video is persisted or transmitted.
 */
class StudyGuardianService : LifecycleService() {
    private val handler = Handler(Looper.getMainLooper())
    private var queryCursor = System.currentTimeMillis()
    private var foregroundPackage: String? = null
    private var lastInteractionAt = System.currentTimeMillis()
    private var lastCameraCheckAt = 0L
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var analysisExecutor: ExecutorService? = null
    private var faceDetector: FaceDetector? = null
    private val processing = AtomicBoolean(false)
    @Volatile private var checkActive = false
    @Volatile private var sampleCount = 0
    @Volatile private var eyesClosedCount = 0
    @Volatile private var headLoweredCount = 0
    @Volatile private var lastFrameAtElapsed = 0L
    private var checkStartedAt = 0L

    private val poll = object : Runnable {
        override fun run() {
            if (!hasRequiredPermissions()) {
                updateNotification("Required permission unavailable · monitoring paused")
                stopSelf()
                return
            }
            val now = System.currentTimeMillis()
            val power = getSystemService(PowerManager::class.java)
            if (power?.isInteractive != true) {
                queryCursor = now
                foregroundPackage = null
                lastInteractionAt = now
                stopCameraCheck()
                updateNotification("Display off · study checks paused")
                handler.postDelayed(this, POLL_MS)
                return
            }

            try {
                val manager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                val events = manager.queryEvents(queryCursor, now)
                val event = UsageEvents.Event()
                while (events.hasNextEvent()) {
                    events.getNextEvent(event)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        when (event.eventType) {
                            UsageEvents.Event.ACTIVITY_RESUMED -> {
                                foregroundPackage = event.packageName
                                if (event.packageName == YOUTUBE_PACKAGE) lastInteractionAt = event.timeStamp
                            }
                            UsageEvents.Event.ACTIVITY_PAUSED -> {
                                if (foregroundPackage == event.packageName) foregroundPackage = null
                            }
                            UsageEvents.Event.USER_INTERACTION -> {
                                if (event.packageName == YOUTUBE_PACKAGE) lastInteractionAt = event.timeStamp
                            }
                        }
                    } else {
                        when (event.eventType) {
                            UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                                foregroundPackage = event.packageName
                                if (event.packageName == YOUTUBE_PACKAGE) lastInteractionAt = event.timeStamp
                            }
                            UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                                if (foregroundPackage == event.packageName) foregroundPackage = null
                            }
                        }
                    }
                }
                queryCursor = now
            } catch (_: SecurityException) {
                updateNotification("Usage Access revoked · monitoring stopped")
                stopSelf()
                return
            }

            if (foregroundPackage == YOUTUBE_PACKAGE && !checkActive &&
                now >= lastInteractionAt && now - lastInteractionAt >= IDLE_TRIGGER_MS &&
                (lastCameraCheckAt == 0L || now - lastCameraCheckAt >= CHECK_COOLDOWN_MS)) {
                lastCameraCheckAt = now
                lastInteractionAt = now
                startCameraCheck()
            }
            handler.postDelayed(this, POLL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startVisibleForeground()
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build()
        faceDetector = FaceDetection.getClient(options)
        analysisExecutor = Executors.newSingleThreadExecutor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!hasRequiredPermissions()) {
            updateNotification("Camera and Usage Access permissions are required")
            stopSelf()
            return START_NOT_STICKY
        }
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_RUNNING, true).apply()
        queryCursor = System.currentTimeMillis() - 5_000L
        lastInteractionAt = System.currentTimeMillis()
        handler.removeCallbacks(poll)
        handler.post(poll)
        updateNotification("Active · waiting for 12 minutes without YouTube interaction")
        return START_NOT_STICKY
    }

    private fun hasRequiredPermissions(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
            (getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager).checkOpNoThrow(
                android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                packageName
            ) == android.app.AppOpsManager.MODE_ALLOWED

    private fun startVisibleForeground() {
        val stopIntent = PendingIntent.getService(
            this, 7302, Intent(this, StudyGuardianService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("JARVIS · YouTube Study Guardian")
            .setContentText("Camera checks are occasional and user-controlled")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "STOP MONITORING", stopIntent)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startCameraCheck() {
        if (checkActive || ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        checkActive = true
        sampleCount = 0
        eyesClosedCount = 0
        headLoweredCount = 0
        lastFrameAtElapsed = 0L
        checkStartedAt = android.os.SystemClock.elapsedRealtime()
        updateNotification("Brief on-device alertness check · camera active")
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                imageAnalysis = analysis
                analysis.setAnalyzer(analysisExecutor!!) { proxy ->
                    val elapsed = android.os.SystemClock.elapsedRealtime()
                    val mediaImage = proxy.image
                    if (mediaImage == null || elapsed - lastFrameAtElapsed < FRAME_SAMPLE_INTERVAL_MS ||
                        !processing.compareAndSet(false, true)) {
                        proxy.close()
                    } else {
                        lastFrameAtElapsed = elapsed
                        try {
                            val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
                            faceDetector!!.process(image)
                                .addOnSuccessListener { faces ->
                                    if (faces.isNotEmpty()) {
                                        val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                                        if (face != null) {
                                            sampleCount++
                                            val left = face.leftEyeOpenProbability
                                            val right = face.rightEyeOpenProbability
                                            if (left != null && right != null && left < EYE_CLOSED_THRESHOLD && right < EYE_CLOSED_THRESHOLD) {
                                                eyesClosedCount++
                                            }
                                            if (face.headEulerAngleX > HEAD_LOWERED_PITCH_DEGREES) headLoweredCount++
                                        }
                                    }
                                }
                                .addOnCompleteListener {
                                    proxy.close()
                                    processing.set(false)
                                    if (android.os.SystemClock.elapsedRealtime() - checkStartedAt >= SAMPLE_WINDOW_MS) finishCameraCheck()
                                }
                        } catch (_: Exception) {
                            proxy.close()
                            processing.set(false)
                        }
                    }
                }
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                handler.postDelayed({ if (checkActive) finishCameraCheck() }, SAMPLE_WINDOW_MS + 2_000L)
            } catch (_: Exception) {
                finishCameraCheck(cameraUnavailable = true)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun finishCameraCheck(cameraUnavailable: Boolean = false) {
        if (!checkActive) return
        checkActive = false
        cameraProvider?.unbindAll()
        imageAnalysis?.clearAnalyzer()
        imageAnalysis = null
        if (cameraUnavailable) {
            updateNotification("Camera check unavailable · no conclusion made")
            return
        }
        val enoughSamples = sampleCount >= MIN_VALID_SAMPLES
        val eyesClosedRatio = if (sampleCount > 0) eyesClosedCount.toFloat() / sampleCount else 0f
        val loweredRatio = if (sampleCount > 0) headLoweredCount.toFloat() / sampleCount else 0f
        val likelyDrowsy = enoughSamples &&
            (eyesClosedRatio >= EYES_CLOSED_RATIO ||
                (loweredRatio >= HEAD_LOWERED_RATIO && eyesClosedRatio >= SECONDARY_EYE_CLOSED_RATIO))
        if (likelyDrowsy) {
            postCheckIn("Possible drowsiness cues detected. Take a short reset if you need one.")
        } else if (enoughSamples) {
            updateNotification("Check complete · no strong drowsiness cues detected")
        } else {
            updateNotification("Could not get a clear face sample · no conclusion made")
        }
    }

    private fun stopCameraCheck() {
        if (!checkActive) return
        checkActive = false
        cameraProvider?.unbindAll()
        imageAnalysis?.clearAnalyzer()
        imageAnalysis = null
    }

    private fun postCheckIn(message: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("JARVIS · Study check-in")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        getSystemService(NotificationManager::class.java).notify(CHECKIN_NOTIFICATION_ID, notification)
        updateNotification("Study check-in sent · monitoring continues")
    }

    private fun createNotificationChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            android.app.NotificationChannel(CHANNEL_ID, "JARVIS Study Guardian", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun updateNotification(message: String) {
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("JARVIS · YouTube Study Guardian")
            .setContentText(message)
            .setOngoing(true)
            .addAction(
                android.R.drawable.ic_media_pause, "STOP MONITORING",
                PendingIntent.getService(this, 7302,
                    Intent(this, StudyGuardianService::class.java).setAction(ACTION_STOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            ).build()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, n)
    }

    override fun onDestroy() {
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_RUNNING, false).apply()
        handler.removeCallbacksAndMessages(null)
        stopCameraCheck()
        try { faceDetector?.close() } catch (_: Exception) { }
        analysisExecutor?.shutdown()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.nexora.jarvis.vision.STOP_STUDY_GUARDIAN"
        const val PREFS = "jarvis_youtube_study_guardian"
        const val KEY_RUNNING = "monitoring_running"
        private const val YOUTUBE_PACKAGE = "com.google.android.youtube"
        private const val CHANNEL_ID = "jarvis_youtube_study_guardian"
        private const val NOTIFICATION_ID = 7301
        private const val CHECKIN_NOTIFICATION_ID = 7303
        private const val POLL_MS = 15_000L
        private const val IDLE_TRIGGER_MS = 12 * 60 * 1000L
        private const val CHECK_COOLDOWN_MS = 12 * 60 * 1000L
        private const val SAMPLE_WINDOW_MS = 8_000L
        private const val FRAME_SAMPLE_INTERVAL_MS = 1_000L
        private const val MIN_VALID_SAMPLES = 5
        private const val EYE_CLOSED_THRESHOLD = 0.25f
        private const val EYES_CLOSED_RATIO = 0.60f
        private const val SECONDARY_EYE_CLOSED_RATIO = 0.25f
        private const val HEAD_LOWERED_PITCH_DEGREES = 28f
        private const val HEAD_LOWERED_RATIO = 0.65f
    }
}
