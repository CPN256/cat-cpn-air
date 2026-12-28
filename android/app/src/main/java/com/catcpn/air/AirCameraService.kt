package com.catcpn.air

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.ImageFormat
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log

class AirCameraService : Service() {
    private var camera: CameraDevice? = null
    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    private var session: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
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
        openFrontCamera()
        return START_NOT_STICKY
    }

    private fun openFrontCamera() {
        if (camera != null) return
        cameraThread = HandlerThread("CatCpnAirCamera").also { it.start() }
        cameraHandler = Handler(cameraThread!!.looper)
        try {
            val manager = getSystemService(CAMERA_SERVICE) as CameraManager
            val frontId = manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) ==
                    android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
            } ?: manager.cameraIdList.firstOrNull()
            if (frontId == null) { Log.e(TAG, "No camera found"); stopSelf(); return }

            manager.openCamera(frontId, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    camera = device
                    startCameraStream(device)
                }
                override fun onDisconnected(device: CameraDevice) {
                    device.close(); camera = null; stopSelf()
                }
                override fun onError(device: CameraDevice, error: Int) {
                    device.close(); camera = null
                    Log.e(TAG, "Camera error: $error"); stopSelf()
                }
            }, cameraHandler)
        } catch (e: SecurityException) {
            Log.e(TAG, "Camera permission missing", e); stopSelf()
        } catch (e: CameraAccessException) {
            Log.e(TAG, "Unable to access camera", e); stopSelf()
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
                source.acquireLatestImage()?.close()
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
                    Log.i(TAG, "Camera stream active. Frames are drained locally; no recording or upload.")
                }
                override fun onConfigureFailed(failed: CameraCaptureSession) {
                    Log.e(TAG, "Camera stream configuration failed")
                    stopSelf()
                }
            }, cameraHandler)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to start camera stream", e)
            stopSelf()
        }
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
        val stopIntent = PendingIntent.getService(this, 1,
            Intent(this, AirCameraService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID)
            else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder.setContentTitle("CAT CPN AIR is active")
            .setContentText("Front camera in use • Tap STOP to end")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "STOP", stopIntent).build())
            .build()
    }

    override fun onDestroy() {
        session?.close(); session = null
        camera?.close(); camera = null
        imageReader?.close(); imageReader = null
        cameraThread?.quitSafely(); cameraThread = null; cameraHandler = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "CatCpnAir"
        private const val CHANNEL_ID = "cat_cpn_air_active"
        private const val NOTIFICATION_ID = 7301
        private const val ACTION_STOP = "com.catcpn.air.STOP"
    }
}
