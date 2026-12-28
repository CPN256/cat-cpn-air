package com.catcpn.air

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.io.ByteArrayOutputStream
import kotlin.math.hypot

class AirCameraService : Service() {
    private var camera: CameraDevice? = null
    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    private var session: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var handLandmarker: HandLandmarker? = null
    private var windowManager: WindowManager? = null
    private var cursorOverlay: AirCursorOverlay? = null
    private var lastFrameAt = 0L
    private var wasPinching = false
    private var lastGestureClickAt = 0L
    private var lastCursorX = 0f
    private var lastCursorY = 0f
    private var previousIndexY = -1f
    private var previousIndexX = -1f
    private var lastAirScrollAt = 0L
    private var navigationPose = ""
    private var navigationPoseSince = 0L
    private var lastNavigationAt = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        } else startForeground(NOTIFICATION_ID, notification)
        showCursorOverlay()
        initializeHandLandmarker()
        openFrontCamera()
        return START_NOT_STICKY
    }

    private fun initializeHandLandmarker() {
        try {
            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
                .setRunningMode(RunningMode.VIDEO)
                .setNumHands(1)
                .setMinHandDetectionConfidence(0.55f)
                .setMinHandPresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .build()
            handLandmarker = HandLandmarker.createFromOptions(this, options)
        } catch (e: Exception) {
            Log.e(TAG, "Hand model could not be loaded", e)
            stopSelf()
        }
    }

    private fun showCursorOverlay() {
        if (!android.provider.Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Overlay permission not granted; cursor hidden")
            return
        }
        try {
            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
            cursorOverlay = AirCursorOverlay(this)
            windowManager?.addView(cursorOverlay, AirCursorOverlay.layoutParams())
        } catch (e: Exception) {
            Log.e(TAG, "Could not show cursor overlay", e)
        }
    }

    private fun openFrontCamera() {
        if (camera != null) return
        cameraThread = HandlerThread("CatCpnAirCamera").also { it.start() }
        cameraHandler = Handler(cameraThread!!.looper)
        try {
            val manager = getSystemService(CAMERA_SERVICE) as CameraManager
            val frontId = manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
            } ?: manager.cameraIdList.firstOrNull()
            if (frontId == null) { Log.e(TAG, "No camera found"); stopSelf(); return }
            manager.openCamera(frontId, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) { camera = device; startCameraStream(device) }
                override fun onDisconnected(device: CameraDevice) { device.close(); camera = null; stopSelf() }
                override fun onError(device: CameraDevice, error: Int) {
                    device.close(); camera = null; Log.e(TAG, "Camera error: $error"); stopSelf()
                }
            }, cameraHandler)
        } catch (e: Exception) {
            Log.e(TAG, "Camera startup failed", e); stopSelf()
        }
    }

    @Suppress("DEPRECATION")
    private fun startCameraStream(device: CameraDevice) {
        try {
            val reader = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 2)
            imageReader = reader
            reader.setOnImageAvailableListener({ source ->
                val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val now = System.currentTimeMillis()
                    if (now - lastFrameAt >= FRAME_INTERVAL_MS) {
                        lastFrameAt = now
                        analyzeFrame(image)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Frame analysis failed", e)
                } finally { image.close() }
            }, cameraHandler)

            device.createCaptureSession(listOf(reader.surface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(configured: CameraCaptureSession) {
                    if (camera !== device) { configured.close(); return }
                    session = configured
                    val request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                        addTarget(reader.surface)
                        set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                    }.build()
                    configured.setRepeatingRequest(request, null, cameraHandler)
                    Log.i(TAG, "Hand tracking camera stream active")
                }
                override fun onConfigureFailed(failed: CameraCaptureSession) {
                    Log.e(TAG, "Camera stream configuration failed"); stopSelf()
                }
            }, cameraHandler)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to start camera stream", e); stopSelf()
        }
    }

    private fun analyzeFrame(image: Image) {
        val bitmap = imageToBitmap(image) ?: return
        val mirrored = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { preScale(-1f, 1f) }, true)
        if (mirrored !== bitmap) bitmap.recycle()
        val mpImage = BitmapImageBuilder(mirrored).build()
        try {
            val result = handLandmarker?.detectForVideo(mpImage, System.currentTimeMillis()) ?: return
            updateCursor(result)
        } finally {
            mirrored.recycle()
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        val width = image.width
        val height = image.height
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val nv21 = ByteArray(width * height * 3 / 2)
        var output = 0
        val yBuffer = yPlane.buffer
        for (row in 0 until height) {
            val rowStart = row * yPlane.rowStride
            for (col in 0 until width) nv21[output++] = yBuffer.get(rowStart + col * yPlane.pixelStride)
        }
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        for (row in 0 until height / 2) {
            for (col in 0 until width / 2) {
                val uvIndexU = row * uPlane.rowStride + col * uPlane.pixelStride
                val uvIndexV = row * vPlane.rowStride + col * vPlane.pixelStride
                nv21[output++] = vBuffer.get(uvIndexV)
                nv21[output++] = uBuffer.get(uvIndexU)
            }
        }
        val yuv = android.graphics.YuvImage(nv21, ImageFormat.NV21, width, height, null)
        val bytes = ByteArrayOutputStream()
        if (!yuv.compressToJpeg(android.graphics.Rect(0, 0, width, height), 72, bytes)) return null
        return BitmapFactory.decodeByteArray(bytes.toByteArray(), 0, bytes.size())
    }

    private fun updateCursor(result: HandLandmarkerResult) {
        val landmarks = result.landmarks()
        if (landmarks.isEmpty() || landmarks[0].size <= 8) {
            cursorOverlay?.post { cursorOverlay?.visibility = android.view.View.INVISIBLE }
            wasPinching = false
            navigationPose = ""
            navigationPoseSince = 0L
            previousIndexY = -1f
            previousIndexX = -1f
            return
        }
        val hand = landmarks[0]
        val indexTip = hand[8]
        val thumbTip = hand[4]
        val pinchDistance = hypot(indexTip.x() - thumbTip.x(), indexTip.y() - thumbTip.y())
        val sensitivity = gestureSensitivity.coerceIn(0, 2)
        val pinchThreshold = when (sensitivity) {
            0 -> PINCH_THRESHOLD_LOW
            2 -> PINCH_THRESHOLD_HIGH
            else -> PINCH_THRESHOLD
        }
        val pinching = pinchDistance < pinchThreshold

        // Two raised fingers enable a deliberate vertical air-swipe.
        val indexExtended = hand[8].y() < hand[6].y()
        val middleExtended = hand[12].y() < hand[10].y()
        val ringExtended = hand[16].y() < hand[14].y()
        val pinkyExtended = hand[20].y() < hand[18].y()
        val ringFolded = !ringExtended
        val pinkyFolded = !pinkyExtended
        val twoFingerPose = indexExtended && middleExtended && ringFolded && pinkyFolded && !pinching
        val openPalmPose = indexExtended && middleExtended && ringExtended && pinkyExtended && !pinching
        val fistPose = !indexExtended && !middleExtended && !ringExtended && !pinkyExtended && !pinching
        val recentsPose = indexExtended && middleExtended && ringExtended && pinkyFolded && !pinching
        val currentIndexX = indexTip.x()
        val currentIndexY = indexTip.y()

        // Navigation requires explicit opt-in and a deliberate hold.
        val requestedNavigation = when {
            openPalmPose -> "home"
            fistPose -> "back"
            recentsPose -> "recents"
            else -> ""
        }
        val navNow = SystemClock.elapsedRealtime()
        val navigationHoldMs = when (sensitivity) {
            0 -> NAVIGATION_HOLD_MS_LOW
            2 -> NAVIGATION_HOLD_MS_HIGH
            else -> NAVIGATION_HOLD_MS
        }
        if (gestureNavigationEnabled && requestedNavigation.isNotEmpty() && !twoFingerPose) {
            if (navigationPose != requestedNavigation) {
                navigationPose = requestedNavigation
                navigationPoseSince = navNow
            } else if (navNow - navigationPoseSince >= navigationHoldMs &&
                navNow - lastNavigationAt >= NAVIGATION_COOLDOWN_MS) {
                val dispatched = CatAccessibilityService.execute(requestedNavigation)
                if (dispatched) {
                    lastNavigationAt = navNow
                    Log.i(TAG, "Air navigation action dispatched: $requestedNavigation")
                }
                navigationPoseSince = navNow
            }
        } else {
            navigationPose = ""
            navigationPoseSince = 0L
        }
        if (gestureScrollEnabled && twoFingerPose && previousIndexY >= 0f) {
            val deltaY = currentIndexY - previousIndexY
            val deltaX = currentIndexX - previousIndexX
            val now = SystemClock.elapsedRealtime()
            if (now - lastAirScrollAt >= AIR_SCROLL_COOLDOWN_MS) {
                when {
                    kotlin.math.abs(deltaY) >= AIR_SCROLL_DELTA &&
                        kotlin.math.abs(deltaY) > kotlin.math.abs(deltaX) -> {
                        val startY = (currentIndexY - deltaY).coerceIn(0f, 1f)
                        val dispatched = CatAccessibilityService.swipeAtNormalized(
                            previousIndexX.coerceIn(0f, 1f), startY,
                            currentIndexX.coerceIn(0f, 1f), currentIndexY.coerceIn(0f, 1f)
                        )
                        if (dispatched) {
                            lastAirScrollAt = now
                            Log.i(TAG, "Two-finger vertical air scroll dispatched")
                        }
                    }
                    kotlin.math.abs(deltaX) >= AIR_SWIPE_DELTA &&
                        kotlin.math.abs(deltaX) > kotlin.math.abs(deltaY) -> {
                        val startX = (currentIndexX - deltaX).coerceIn(0f, 1f)
                        val dispatched = CatAccessibilityService.swipeAtNormalized(
                            startX, previousIndexY.coerceIn(0f, 1f),
                            currentIndexX.coerceIn(0f, 1f), currentIndexY.coerceIn(0f, 1f)
                        )
                        if (dispatched) {
                            lastAirScrollAt = now
                            Log.i(TAG, "Two-finger horizontal air swipe dispatched")
                        }
                    }
                }
            }
        }
        previousIndexX = currentIndexX
        previousIndexY = currentIndexY
        val smooth = 0.35f
        lastCursorX = if (lastCursorX == 0f) indexTip.x() else lastCursorX * (1f - smooth) + indexTip.x() * smooth
        lastCursorY = if (lastCursorY == 0f) indexTip.y() else lastCursorY * (1f - smooth) + indexTip.y() * smooth
        cursorOverlay?.post {
            cursorOverlay?.visibility = android.view.View.VISIBLE
            cursorOverlay?.moveTo(lastCursorX, lastCursorY, pinching)
        }
        // Mirror the live hand pointer into the optional Air Space desktop.
        AirSpaceActivity.updateHand(lastCursorX, lastCursorY, pinching)
        if (pinching && !wasPinching) {
            Log.i(TAG, "AIR pinch/select gesture detected")
            if (gestureClickEnabled) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastGestureClickAt >= GESTURE_CLICK_COOLDOWN_MS) {
                    lastGestureClickAt = now
                    val clicked = CatAccessibilityService.tapAtNormalized(lastCursorX, lastCursorY)
                    Log.i(TAG, if (clicked) "Gesture tap dispatched at cursor coordinates" else "Gesture tap ignored: Accessibility gesture dispatch unavailable")
                }
            }
        }
        wasPinching = pinching
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "AIR Control active", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Visible status while CAT CPN AIR uses the camera"
            }
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val catIntent = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stopIntent = PendingIntent.getService(this, 1, Intent(this, AirCameraService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID)
            else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder.setContentTitle("CAT CPN AIR is active")
            .setContentText("Hand tracking • Clicks ${if (gestureClickEnabled) "ON" else "OFF"} • Navigation ${if (gestureNavigationEnabled) "ON" else "OFF"}")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(null, "OPEN CAT", catIntent).build())
            .addAction(Notification.Action.Builder(null, "STOP", stopIntent).build())
            .build()
    }

    override fun onDestroy() {
        isRunning = false
        try { windowManager?.removeView(cursorOverlay) } catch (_: Exception) {}
        cursorOverlay = null; windowManager = null
        session?.close(); session = null
        camera?.close(); camera = null
        imageReader?.close(); imageReader = null
        handLandmarker?.close(); handLandmarker = null
        cameraThread?.quitSafely(); cameraThread = null; cameraHandler = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile var isRunning = false
            private set
        @Volatile var gestureClickEnabled = false
        @Volatile var gestureScrollEnabled = false
        @Volatile var gestureNavigationEnabled = false
        @Volatile var gestureSensitivity = 1
        private const val TAG = "CatCpnAir"
        private const val CHANNEL_ID = "cat_cpn_air_active"
        private const val NOTIFICATION_ID = 7301
        private const val ACTION_STOP = "com.catcpn.air.STOP"
        private const val FRAME_INTERVAL_MS = 100L
        private const val PINCH_THRESHOLD_LOW = 0.045f
        private const val PINCH_THRESHOLD = 0.055f
        private const val PINCH_THRESHOLD_HIGH = 0.07f
        private const val GESTURE_CLICK_COOLDOWN_MS = 1200L
        private const val AIR_SCROLL_DELTA = 0.12f
        private const val AIR_SWIPE_DELTA = 0.16f
        private const val AIR_SCROLL_COOLDOWN_MS = 700L
        private const val NAVIGATION_HOLD_MS_LOW = 1200L
        private const val NAVIGATION_HOLD_MS = 900L
        private const val NAVIGATION_HOLD_MS_HIGH = 650L
        private const val NAVIGATION_COOLDOWN_MS = 1800L
    }
}
