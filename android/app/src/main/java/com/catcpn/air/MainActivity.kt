package com.catcpn.air

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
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
            text = "NATIVE AIR CONTROL PROTOTYPE"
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
            text = "When active, the front camera runs with a persistent Stop notification. This prototype establishes the visible foreground-camera foundation. Hand tracking and cross-app gesture actions are the next milestones."
            textSize = 13f
            setTextColor(0xFFB8D8C8.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 0)
        }
        layout.addView(title); layout.addView(subtitle); layout.addView(status)
        layout.addView(start); layout.addView(stop); layout.addView(note)
        setContentView(layout)
    }

    private fun requestRequiredPermissions() {
        val needed = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), REQUEST_PERMISSIONS)
        } else {
            startAirService()
        }
    }

    private fun startAirService() {
        val intent = Intent(this, AirCameraService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        status.text = "Status: starting — check the persistent notification"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            val cameraGranted = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            val notificationsGranted = Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (cameraGranted && notificationsGranted) startAirService()
            else status.text = "Allow camera and notifications to keep the visible AIR Control service running."
        }
    }

    companion object { private const val REQUEST_PERMISSIONS = 401 }
}
