package com.catcpn.air

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 40, 32, 40)
            setBackgroundColor(0xFF07130F.toInt())
        }
        val title = TextView(this).apply {
            text = "CAT CPN AIR"
            textSize = 30f
            setTextColor(0xFF69F0AE.toInt())
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "NATIVE HAND-TRACKING PROTOTYPE"
            textSize = 13f
            setTextColor(0xFFB8D8C8.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 28)
        }
        status = TextView(this).apply {
            text = "Status: stopped"
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 24)
        }
        val start = Button(this).apply {
            text = "START AIR CONTROL"
            setOnClickListener { requestRequiredPermissions() }
        }
        val stop = Button(this).apply {
            text = "STOP AIR CONTROL"
            setOnClickListener {
                stopService(Intent(this@MainActivity, AirCameraService::class.java))
                status.text = "Status: stopped"
            }
        }
        val note = TextView(this).apply {
            text = "AIR uses the front camera to track one hand. A floating cursor follows your index finger; pinch gives a visual selection pulse. Enable Display over other apps when Android asks. This milestone does not yet tap or launch other apps."
            textSize = 13f
            setTextColor(0xFFB8D8C8.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 0)
        }
        layout.addView(title); layout.addView(subtitle); layout.addView(status)
        layout.addView(start); layout.addView(stop); layout.addView(note)
        setContentView(layout)
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized && AirCameraService.isRunning) status.text = "Status: AIR tracking active"
    }

    private fun requestRequiredPermissions() {
        val needed = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQUEST_PERMISSIONS)
        else requestOverlayPermission()
    }

    private fun requestOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            status.text = "Enable CAT CPN AIR in Display over other apps, then return here."
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            startActivityForResult(intent, REQUEST_OVERLAY)
        } else startAirService()
    }

    @Deprecated("Android activity result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_OVERLAY) {
            if (Settings.canDrawOverlays(this)) startAirService()
            else status.text = "Overlay permission is needed for the floating cursor."
        }
    }

    private fun startAirService() {
        val intent = Intent(this, AirCameraService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        status.text = "Status: starting hand tracking — check notification"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            val cameraGranted = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            val notificationsGranted = Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (cameraGranted && notificationsGranted) requestOverlayPermission()
            else status.text = "Allow camera and notifications to start AIR Control."
        }
    }

    companion object {
        private const val REQUEST_PERMISSIONS = 401
        private const val REQUEST_OVERLAY = 402
    }
}
