package com.catcpn.air

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var status: TextView
    private lateinit var conversation: TextView
    private lateinit var input: EditText
    private lateinit var gestureClickButton: Button
    private lateinit var gestureScrollButton: Button
    private lateinit var gestureNavigationButton: Button
    private lateinit var sensitivityButton: Button
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val pendingSpeech = ArrayDeque<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        AirCameraService.gestureSensitivity = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_SENSITIVITY, 1).coerceIn(0, 2)
        buildScreen()
        appendMessage("CAT", "Hello. I'm CAT, your CAT CPN AIR assistant. You can type or tap the microphone to talk.")
    }

    private fun buildScreen() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(0xFF07130F.toInt())
        }
        val title = TextView(this).apply {
            text = "CAT CPN AIR"
            textSize = 28f
            setTextColor(0xFF69F0AE.toInt())
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "AIR CONTROL + CAT VOICE ASSISTANT"
            textSize = 12f
            setTextColor(0xFFB8D8C8.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 16)
        }
        status = TextView(this).apply {
            text = "AIR status: stopped"
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 12)
        }
        val start = Button(this).apply {
            text = "START AIR CONTROL"
            setOnClickListener { requestRequiredPermissions() }
        }
        val airSpace = Button(this).apply {
            text = "OPEN AIR SPACE — 3D DESKTOP"
            setOnClickListener { startActivity(Intent(this@MainActivity, AirSpaceActivity::class.java)) }
        }
        val stop = Button(this).apply {
            text = "STOP AIR CONTROL"
            setOnClickListener {
                AirCameraService.gestureClickEnabled = false
                AirCameraService.gestureScrollEnabled = false
                AirCameraService.gestureNavigationEnabled = false
                refreshGestureClickButton()
                refreshGestureScrollButton()
                refreshGestureNavigationButton()
                stopService(Intent(this@MainActivity, AirCameraService::class.java))
                status.text = "AIR status: stopped"
                respond("Air control stopped. Gesture clicks are off.")
            }
        }
        val catStart = Button(this).apply {
            text = "START CAT LISTENING"
            setOnClickListener { requestCatStart() }
        }
        val catStop = Button(this).apply {
            text = "STOP CAT LISTENING"
            setOnClickListener { stopService(Intent(this@MainActivity, CatAssistantService::class.java)); respond("CAT stopped listening.") }
        }
        val screenControl = Button(this).apply {
            text = "ENABLE CAT SCREEN CONTROL"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                respond("Android Accessibility settings opened. Find CAT CPN AIR under installed services and enable it only if you want CAT to control supported screen actions.")
            }
        }
        gestureClickButton = Button(this).apply {
            setOnClickListener {
                if (AirCameraService.gestureClickEnabled) {
                    AirCameraService.gestureClickEnabled = false
                    respond("Gesture clicks are OFF. Pinches will move the cursor but won't activate controls.")
                } else if (!CatAccessibilityService.isEnabled()) {
                    respond("First enable CAT screen control in Android Accessibility settings. Gesture clicks remain OFF until you enable it here.")
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } else {
                    AirCameraService.gestureClickEnabled = true
                    respond("Gesture clicks are ON. A pinch taps the screen at the cursor position. Test on harmless controls first, and turn this off whenever you do not want taps.")
                }
                refreshGestureClickButton()
            }
        }
        refreshGestureClickButton()
        gestureScrollButton = Button(this).apply {
            setOnClickListener {
                if (AirCameraService.gestureScrollEnabled) {
                    AirCameraService.gestureScrollEnabled = false
                    respond("Air scrolling is OFF.")
                } else if (!CatAccessibilityService.isEnabled()) {
                    respond("First enable CAT screen control in Android Accessibility settings. Air scrolling remains OFF until enabled here.")
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } else {
                    AirCameraService.gestureScrollEnabled = true
                    respond("Air scrolling is ON. Raise your index and middle fingers, keep the other fingers folded, then move your hand up or down.")
                }
                refreshGestureScrollButton()
            }
        }
        refreshGestureScrollButton()
        gestureNavigationButton = Button(this).apply {
            setOnClickListener {
                if (AirCameraService.gestureNavigationEnabled) {
                    AirCameraService.gestureNavigationEnabled = false
                    respond("Air navigation is OFF.")
                } else if (!CatAccessibilityService.isEnabled()) {
                    respond("First enable CAT screen control in Android Accessibility settings. Air navigation remains OFF.")
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } else {
                    AirCameraService.gestureNavigationEnabled = true
                    respond("Air navigation is ON. Hold an open palm for Home, a closed fist for Back, or three raised fingers with the little finger folded for Recent Apps.")
                }
                refreshGestureNavigationButton()
            }
        }
        refreshGestureNavigationButton()
        sensitivityButton = Button(this).apply {
            setOnClickListener {
                AirCameraService.gestureSensitivity = (AirCameraService.gestureSensitivity + 1) % 3
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                    .putInt(PREF_SENSITIVITY, AirCameraService.gestureSensitivity).apply()
                refreshSensitivityButton()
                val label = when (AirCameraService.gestureSensitivity) {
                    0 -> "Low sensitivity: gestures need more deliberate movement."
                    1 -> "Normal sensitivity selected."
                    else -> "High sensitivity: gestures respond more easily. Accidental triggers may be more likely."
                }
                respond(label)
            }
        }
        refreshSensitivityButton()
        val assistantTitle = TextView(this).apply {
            text = "CAT — VOICE ASSISTANT"
            textSize = 18f
            setTextColor(0xFF69F0AE.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 8)
        }
        conversation = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(12, 12, 12, 12)
            text = "CAT is ready."
        }
        val scroll = ScrollView(this).apply {
            addView(conversation)
            setBackgroundColor(0xFF10231B.toInt())
        }
        input = EditText(this).apply {
            hint = "Ask CAT something..."
            setHintTextColor(0xFF9BB8A8.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setSingleLine(true)
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val send = Button(this).apply {
            text = "SEND"
            setOnClickListener {
                val question = input.text.toString().trim()
                if (question.isNotEmpty()) { input.text.clear(); handleCommand(question) }
            }
        }
        val mic = Button(this).apply {
            text = "🎙 TALK"
            setOnClickListener { beginListening() }
        }
        row.addView(send, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(mic, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val note = TextView(this).apply {
            text = "Privacy: CAT listens only after you tap START CAT LISTENING. A persistent notification and Android microphone indicator remain visible. Say “Hey CAT” before a command. Android may use its speech-recognition provider; offline recognition depends on the provider installed on your phone. CAT cannot unlock the phone. Gesture clicks and air scrolling are optional and default OFF. Two raised fingers can scroll vertically when air scrolling is enabled."
            textSize = 12f
            setTextColor(0xFFB8D8C8.toInt())
            setPadding(0, 12, 0, 0)
        }
        layout.addView(title); layout.addView(subtitle); layout.addView(status)
        layout.addView(airSpace); layout.addView(start); layout.addView(stop); layout.addView(catStart); layout.addView(catStop); layout.addView(screenControl); layout.addView(gestureClickButton); layout.addView(gestureScrollButton); layout.addView(gestureNavigationButton); layout.addView(sensitivityButton); layout.addView(assistantTitle)
        layout.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        layout.addView(input); layout.addView(row); layout.addView(note)
        setContentView(layout)
    }

    private fun refreshGestureClickButton() {
        if (::gestureClickButton.isInitialized) {
            gestureClickButton.text = if (AirCameraService.gestureClickEnabled) "GESTURE CLICKS: ON (TAP TO TURN OFF)" else "GESTURE CLICKS: OFF (TAP TO ENABLE)"
        }
    }

    private fun refreshGestureScrollButton() {
        if (::gestureScrollButton.isInitialized) {
            gestureScrollButton.text = if (AirCameraService.gestureScrollEnabled) "AIR SCROLL: ON (TAP TO TURN OFF)" else "AIR SCROLL: OFF (TAP TO ENABLE)"
        }
    }

    private fun refreshGestureNavigationButton() {
        if (::gestureNavigationButton.isInitialized) {
            gestureNavigationButton.text = if (AirCameraService.gestureNavigationEnabled) "AIR NAVIGATION: ON (TAP TO TURN OFF)" else "AIR NAVIGATION: OFF (TAP TO ENABLE)"
        }
    }

    private fun refreshSensitivityButton() {
        if (::sensitivityButton.isInitialized) {
            val label = when (AirCameraService.gestureSensitivity) {
                0 -> "GESTURE SENSITIVITY: LOW"
                1 -> "GESTURE SENSITIVITY: NORMAL"
                else -> "GESTURE SENSITIVITY: HIGH"
            }
            sensitivityButton.text = "$label (TAP TO CHANGE)"
        }
    }

    override fun onInit(statusCode: Int) {
        if (statusCode != TextToSpeech.SUCCESS) {
            ttsReady = false
            appendMessage("CAT", "Text-to-speech could not start. Check that an English speech voice is installed in Android Settings.")
            return
        }
        val engine = tts ?: return
        var languageResult = engine.setLanguage(Locale.UK)
        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            languageResult = engine.setLanguage(Locale.US)
        }
        ttsReady = languageResult != TextToSpeech.LANG_MISSING_DATA &&
            languageResult != TextToSpeech.LANG_NOT_SUPPORTED
        if (!ttsReady) {
            appendMessage("CAT", "No supported English speech voice was found. Install an English voice in Android Text-to-speech settings.")
            return
        }
        engine.setSpeechRate(0.96f)
        while (pendingSpeech.isNotEmpty()) {
            val next = pendingSpeech.removeFirst()
            engine.speak(next, TextToSpeech.QUEUE_ADD, null, "cat_activity_voice")
        }
    }

    private fun appendMessage(who: String, message: String) {
        if (!::conversation.isInitialized) return
        conversation.append("\n\n$who: $message")
    }

    private fun respond(message: String) {
        appendMessage("CAT", message)
        if (ttsReady && tts != null) {
            tts?.speak(message, TextToSpeech.QUEUE_ADD, null, "cat_reply")
        } else {
            if (pendingSpeech.size >= 8) pendingSpeech.removeFirst()
            pendingSpeech.addLast(message)
        }
    }

    private fun handleCommand(raw: String) {
        appendMessage("YOU", raw)
        val command = raw.lowercase(Locale.ROOT)
        when {
            command.contains("hello") || command.contains("hi cat") -> respond("Hello. CAT is ready.")
            command.contains("time") -> {
                val time = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.UK))
                respond("The time is $time.")
            }
            command.contains("start air") || command == "start" -> {
                respond("Starting air control. Please approve the camera and overlay permissions if Android asks.")
                requestRequiredPermissions()
            }
            command.contains("stop air") || command == "stop" -> {
                AirCameraService.gestureClickEnabled = false
                AirCameraService.gestureScrollEnabled = false
                refreshGestureClickButton()
                refreshGestureScrollButton()
                stopService(Intent(this, AirCameraService::class.java))
                status.text = "AIR status: stopped"
                respond("Air control stopped. Gesture clicks are off.")
            }
            command.contains("what can you do") || command.contains("help") ->
                respond("I can start or stop AIR control, tell you the time, and answer basic built-in commands. Voice input uses the phone's speech recognition service. Screen control is optional and requires enabling CAT CPN AIR in Android Accessibility settings.")
            command.contains("open settings") ->
                respond("Opening Android settings.") .also { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            else -> respond("I heard you. I currently support basic phone commands. More assistant skills can be added in the next version.")
        }
    }

    private fun requestCatStart() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_CAT_AUDIO)
            return
        }
        startCatService()
    }

    private fun startCatService() {
        val intent = Intent(this, CatAssistantService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        respond("CAT is starting. You can lock the phone after the listening notification appears.")
    }

    private fun beginListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            respond("Speech recognition is not available on this phone right now.")
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            return
        }
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).also { recognizer ->
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { appendMessage("CAT", "Listening...") }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) { appendMessage("CAT", "I couldn't recognise that. Tap TALK and try again.") }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!spoken.isNullOrBlank()) handleCommand(spoken)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.UK.toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            recognizer.startListening(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized && AirCameraService.isRunning) status.text = "AIR status: tracking active"
        refreshGestureClickButton()
        refreshGestureScrollButton()
        refreshGestureNavigationButton()
        refreshSensitivityButton()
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
            startActivityForResult(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), REQUEST_OVERLAY)
        } else startAirService()
    }

    @Suppress("DEPRECATION")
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
            val notificationsGranted = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (cameraGranted && notificationsGranted) requestOverlayPermission()
            else status.text = "Allow camera and notifications to start AIR Control."
        } else if (requestCode == REQUEST_CAT_AUDIO) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startCatService()
            else appendMessage("CAT", "Microphone permission was not granted.")
        } else if (requestCode == REQUEST_AUDIO) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginListening()
            else appendMessage("CAT", "Microphone permission was not granted.")
        }
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_PERMISSIONS = 401
        private const val REQUEST_OVERLAY = 402
        private const val REQUEST_AUDIO = 403
        private const val REQUEST_CAT_AUDIO = 404
        private const val PREFS_NAME = "cat_cpn_air_settings"
        private const val PREF_SENSITIVITY = "gesture_sensitivity"
    }
}
