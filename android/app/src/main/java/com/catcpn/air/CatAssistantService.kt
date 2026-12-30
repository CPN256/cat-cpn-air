package com.catcpn.air

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.content.IntentFilter
import android.view.KeyEvent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * User-started, visible voice assistant. It only executes commands prefixed by
 * "CAT" or "Hey CAT". Android's speech recognition provider performs recognition;
 * this service does not save audio or transcripts.
 */
class CatAssistantService : Service(), TextToSpeech.OnInitListener {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var restarting = false
    private var flashlightOn = false
    private val pendingSpeech = ArrayDeque<String>()

    override fun onCreate() {
        super.onCreate()
        createChannel()
        tts = TextToSpeech(this, this)
        val power = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CatCpnAir:CatListening").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else startForeground(NOTIFICATION_ID, notification)
        startRecognition()
        return START_NOT_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "CAT voice assistant", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Visible notification while CAT is listening for your voice commands"
                setShowBadge(false)
            }
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(this, 10, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 11,
            Intent(this, CatAssistantService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID)
            else @Suppress("DEPRECATION") Notification.Builder(this)
        return builder.setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("CAT is listening")
            .setContentText("Say “Hey CAT” followed by a command • Tap STOP to end")
            .setContentIntent(open)
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(null, "OPEN CAT", open).build())
            .addAction(Notification.Action.Builder(null, "STOP LISTENING", stop).build())
            .build()
    }

    private fun startRecognition() {
        if (!isRunning || restarting || isSpeaking) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speak("Speech recognition is not available on this phone.")
            return
        }
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { speech ->
                speech.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: android.os.Bundle?) {
                        Log.d(TAG, "Speech recognizer ready")
                    }
                    override fun onBeginningOfSpeech() {
                        Log.d(TAG, "Speech input detected")
                    }
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        Log.w(TAG, "Speech recognition error: $error")
                        scheduleRestart(if (error == SpeechRecognizer.ERROR_NETWORK ||
                            error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) 2200L else 1100L)
                    }
                    override fun onResults(results: android.os.Bundle?) {
                        val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!words.isNullOrBlank()) processRecognizedSpeech(words)
                        if (!isSpeaking) scheduleRestart(2600L)
                    }
                    override fun onPartialResults(partialResults: android.os.Bundle?) {}
                    override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
                })
                val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.UK.toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    // Let the installed provider use online recognition when no offline pack is available.
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, Locale.UK.toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 650L)
                }
                speech.startListening(request)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not start speech recognition", e)
            scheduleRestart()
        }
    }

    private fun scheduleRestart(delayMs: Long = 1200L) {
        if (!isRunning || restarting) return
        restarting = true
        mainHandler.postDelayed({
            restarting = false
            if (isRunning) startRecognition()
        }, delayMs)
    }

    private fun processRecognizedSpeech(raw: String) {
        val phrase = raw.lowercase(Locale.ROOT).trim()
        val wakeIndex = when {
            phrase.startsWith("hey cat") -> 7
            phrase.startsWith("okay cat") -> 8
            phrase.startsWith("cat") -> 3
            else -> return
        }
        val command = phrase.drop(wakeIndex).trim(' ', ',', '.', '!')
        if (command.isBlank()) {
            speak("Yes? I'm listening.")
            return
        }
        when {
            command.contains("stop listening") || command.contains("turn off assistant") -> {
                speak("CAT voice assistant is stopping.")
                mainHandler.postDelayed({ stopSelf() }, 900L)
            }
            command.contains("what time") || command == "time" -> {
                val now = LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.UK))
                speak("The time is $now.")
            }
            command.contains("battery status") || command.contains("how much battery") || command.contains("battery level") || command.contains("am i charging") -> reportBatteryStatus()
            command.startsWith("set alarm") || command.startsWith("alarm for") || command.startsWith("wake me at") -> prepareAlarm(command)
            command.contains("stop air") || command.contains("stop hand tracking") -> {
                stopService(Intent(this, AirCameraService::class.java))
                speak("Air control stopped.")
            }
            command.contains("enable screen control") || command.contains("accessibility settings") -> {
                val settings = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    startActivity(settings)
                    speak("Accessibility settings opened. Choose CAT CPN AIR and switch it on only if you want these screen controls.")
                } catch (_: Exception) {
                    speak("Please open Android Settings, then Accessibility, then Installed apps or Downloaded apps, and choose CAT CPN AIR.")
                }
            }
            command == "go home" || command == "home" -> runScreenAction("home", "Going to the Home screen.")
            command == "go back" || command == "back" -> runScreenAction("back", "Going back.")
            command.contains("show recent apps") || command == "recent apps" -> runScreenAction("recents", "Showing recent apps.")
            command.contains("quick settings") || command.contains("open quick panel") -> runScreenAction("quick_settings", "Opening Quick Settings. You can choose a setting on the panel.")
            command.contains("close notifications") || command.contains("close quick settings") || command.contains("dismiss panel") -> runScreenAction("back", "Closing the current panel.")
            command.contains("show notifications") || command == "notifications" -> runScreenAction("notifications", "Opening notifications.")
            command == "tap" || command == "click" || command == "select" -> runScreenAction("click_focused", "Trying to activate the focused control.")
            command == "scroll down" -> runScreenAction("scroll_down", "Scrolling down.")
            command == "scroll up" -> runScreenAction("scroll_up", "Scrolling up.")
            command.startsWith("type ") -> {
                val value = command.removePrefix("type ").trim()
                if (value.isBlank()) speak("Tell me what to type.")
                else runScreenAction("type", "Typing into the focused text field.", value)
            }
            command.startsWith("open ") || command.startsWith("launch ") -> openApp(command.substringAfter(' ').trim())
            command.startsWith("search for ") || command.startsWith("search ") || command.startsWith("google ") ->
                searchWeb(command.removePrefix("search for ").removePrefix("search ").removePrefix("google ").trim())
            command.startsWith("whatsapp ") || command.startsWith("send whatsapp ") || command.startsWith("message ") ->
                prepareWhatsAppMessage(command.removePrefix("send ").removePrefix("whatsapp ").removePrefix("message ").trim())
            command.startsWith("call ") || command.startsWith("dial ") -> prepareCall(command.substringAfter(' ').trim())
            command.contains("turn on flashlight") || command.contains("flashlight on") || command == "torch on" -> {
                setFlashlight(true)
            }
            command.contains("turn off flashlight") || command.contains("flashlight off") || command == "torch off" -> {
                setFlashlight(false)
            }
            command == "toggle flashlight" || command == "toggle torch" -> setFlashlight(!flashlightOn)
            command.contains("play music") || command == "play" || command.contains("resume music") -> {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY, "Resuming media playback.")
            }
            command.contains("pause music") || command == "pause" || command.contains("stop music") -> {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE, "Pausing media playback.")
            }
            command.contains("next song") || command.contains("next track") -> {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Skipping to the next track.")
            }
            command.contains("previous song") || command.contains("previous track") -> {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Going to the previous track.")
            }
            command.contains("volume up") || command.contains("increase volume") || command == "louder" -> {
                adjustMusicVolume(AudioManager.ADJUST_RAISE)
            }
            command.contains("volume down") || command.contains("decrease volume") || command == "quieter" -> {
                adjustMusicVolume(AudioManager.ADJUST_LOWER)
            }
            command.contains("turn off my phone") || command.contains("power off") ->
                speak("Android does not allow CAT to power off your phone directly. Please use the phone's side power button.")
            command.contains("hello") || command.contains("how are you") -> speak("Hello. CAT is ready.")
            command.contains("help") || command.contains("what can you do") ->
                speak("I can tell the time and battery status, prepare alarms in the Clock app, open apps, search the web, open notifications and Quick Settings, control the flashlight, adjust media volume, play or pause media, skip tracks, prepare WhatsApp messages, open the phone dialer, stop AIR control, and stop listening.")
            else -> speak("I heard you say $command. Try saying open followed by an app name, search for followed by words, WhatsApp followed by a message, or call followed by a phone number.")
        }
    }

    private fun prepareAlarm(command: String) {
        val timeText = Regex("""(\d{1,2})(?::(\d{2}))?\s*(am|pm)?""")
            .find(command)?.value?.trim()
        if (timeText == null) {
            speak("Please say a time, for example, set alarm for 7 AM or 7 30 PM.")
            return
        }
        val match = Regex("""(\d{1,2})(?::(\d{2}))?\s*(am|pm)?""").matchEntire(timeText)
        val hourValue = match?.groupValues?.get(1)?.toIntOrNull()
        val minute = match?.groupValues?.get(2)?.takeIf { it.isNotBlank() }?.toIntOrNull() ?: 0
        val meridiem = match?.groupValues?.get(3)?.lowercase(Locale.ROOT).orEmpty()
        if (hourValue == null || minute !in 0..59 ||
            (meridiem.isNotEmpty() && hourValue !in 1..12) ||
            (meridiem.isEmpty() && hourValue !in 0..23)) {
            speak("That time doesn't look valid. Please say a time such as 7 AM or 19 30.")
            return
        }
        val hour = when (meridiem) {
            "am" -> if (hourValue == 12) 0 else hourValue
            "pm" -> if (hourValue == 12) 12 else hourValue + 12
            else -> hourValue
        }
        val alarm = Intent(android.provider.AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour)
            putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute)
            putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, "CAT CPN AIR alarm")
            putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(alarm)
            speak("I've opened the Clock app with that alarm time. Review it and save the alarm.")
        } catch (_: Exception) {
            speak("I couldn't open the Clock app. Please set the alarm manually.")
        }
    }

    private fun reportBatteryStatus() {
        try {
            val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (battery == null) {
                speak("I couldn't read the battery status right now.")
                return
            }
            val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            if (level < 0 || scale <= 0) {
                speak("I couldn't read the battery percentage.")
                return
            }
            val percent = (level * 100) / scale
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            speak("Your battery is at $percent percent. " +
                if (charging) "Your phone is charging." else "Your phone is not charging.")
        } catch (_: Exception) {
            speak("I couldn't read the battery status right now.")
        }
    }

    private fun setFlashlight(enabled: Boolean) {
        try {
            val manager = getSystemService(CAMERA_SERVICE) as CameraManager
            val cameraId = manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (cameraId == null) {
                speak("I couldn't find a camera flash on this phone.")
                return
            }
            manager.setTorchMode(cameraId, enabled)
            flashlightOn = enabled
            speak(if (enabled) "Flashlight switched on." else "Flashlight switched off.")
        } catch (_: SecurityException) {
            speak("CAT needs camera permission to control the flashlight. Open CAT CPN AIR and grant camera permission.")
        } catch (_: Exception) {
            speak("I couldn't change the flashlight. The camera may be in use.")
        }
    }

    private fun sendMediaKey(keyCode: Int, confirmation: String) {
        try {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            speak(confirmation)
        } catch (_: Exception) {
            speak("I couldn't control media playback. Check that a media app is open.")
        }
    }

    private fun adjustMusicVolume(direction: Int) {
        try {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            speak(if (direction == AudioManager.ADJUST_RAISE) "Media volume increased." else "Media volume decreased.")
        } catch (_: Exception) {
            speak("I couldn't change the media volume.")
        }
    }

    private fun runScreenAction(action: String, successMessage: String, text: String = "") {
        if (!CatAccessibilityService.isEnabled()) {
            speak("Screen control is not enabled. Open CAT CPN AIR and tap Enable CAT Screen Control, then enable it in Android Accessibility settings.")
            return
        }
        if (CatAccessibilityService.execute(action, text)) speak(successMessage)
        else speak("That action is not available on the current screen. Make sure the right field or control is focused.")
    }

    private fun openApp(appName: String) {
        if (appName.isBlank()) { speak("Which app should I open?"); return }
        val normalized = appName.lowercase(Locale.ROOT)
        val candidates = packageManager.getInstalledApplications(0)
        val match = candidates.firstOrNull {
            packageManager.getApplicationLabel(it).toString().lowercase(Locale.ROOT) == normalized ||
                packageManager.getApplicationLabel(it).toString().lowercase(Locale.ROOT).contains(normalized)
        }
        val launch = match?.let { packageManager.getLaunchIntentForPackage(it.packageName) }
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { startActivity(launch); speak("Opening ${packageManager.getApplicationLabel(match)}.") }
            catch (_: Exception) { speak("Android blocked opening that app from the background. Unlock your phone and open CAT to try again.") }
        } else speak("I couldn't find an installed app called $appName.")
    }

    private fun searchWeb(query: String) {
        if (query.isBlank()) { speak("What should I search for?"); return }
        val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra("query", query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try { startActivity(intent); speak("Searching the web for $query.") }
        catch (_: Exception) {
            val browser = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { startActivity(browser); speak("Opening search results for $query.") }
            catch (_: Exception) { speak("I couldn't open a browser right now.") }
        }
    }

    private fun prepareWhatsAppMessage(message: String) {
        if (message.isBlank()) { speak("Say the message after WhatsApp."); return }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage("com.whatsapp")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(Intent.createChooser(intent, "Review your WhatsApp message").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            speak("I've prepared that message in WhatsApp. Review it and choose the recipient before sending.")
        } catch (_: Exception) {
            speak("WhatsApp could not be opened. Check that it is installed.")
        }
    }

    private fun prepareCall(target: String) {
        if (target.isBlank()) { speak("Who or what number should I call?"); return }
        val number = target.filter { it.isDigit() || it == '+' }
        if (number.length >= 6) {
            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { startActivity(dial); speak("I've opened the dialer. Check the number and tap call when ready.") }
            catch (_: Exception) { speak("I couldn't open the phone dialer.") }
        } else {
            val contacts = packageManager.getLaunchIntentForPackage("com.google.android.contacts")
                ?: packageManager.getLaunchIntentForPackage("com.android.contacts")
            if (contacts != null) {
                contacts.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { startActivity(contacts); speak("Find $target in Contacts and confirm the call there.") }
                catch (_: Exception) { speak("Open Contacts and choose $target to call.") }
            } else speak("Open Contacts and choose $target. CAT will not place calls without your confirmation.")
        }
    }

    @Volatile private var isSpeaking = false

    private fun speak(message: String) {
        if (message.isBlank()) return
        if (!ttsReady || tts == null) {
            if (pendingSpeech.size >= 8) pendingSpeech.removeFirst()
            pendingSpeech.addLast(message)
            Log.i(TAG, "Queued speech until TTS is ready: $message")
            return
        }
        isSpeaking = true
        val result = tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "cat_voice_reply")
        if (result == TextToSpeech.ERROR) {
            isSpeaking = false
            Log.e(TAG, "Text-to-speech rejected an utterance")
            scheduleRestart(900L)
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false
            Log.e(TAG, "Text-to-speech engine failed to initialise: $status")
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
            Log.e(TAG, "No supported English TTS voice is installed")
            return
        }
        engine.setSpeechRate(0.96f)
        engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { isSpeaking = true }
            override fun onDone(utteranceId: String?) {
                // Reopen the microphone only after the complete TTS queue has drained.
                mainHandler.postDelayed({
                    isSpeaking = tts?.isSpeaking == true
                    if (isRunning && !isSpeaking) scheduleRestart(650L)
                }, 180L)
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    isSpeaking = tts?.isSpeaking == true
                    if (isRunning && !isSpeaking) scheduleRestart(900L)
                }
            }
            override fun onError(utteranceId: String?, errorCode: Int) = onError(utteranceId)
        })
        if (pendingSpeech.isNotEmpty()) {
            val first = pendingSpeech.removeFirst()
            speak(first)
            while (pendingSpeech.isNotEmpty()) {
                tts?.speak(pendingSpeech.removeFirst(), TextToSpeech.QUEUE_ADD, null, "cat_voice_reply")
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        mainHandler.removeCallbacksAndMessages(null)
        if (flashlightOn) setFlashlight(false)
        try { recognizer?.cancel(); recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
        wakeLock = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else @Suppress("DEPRECATION") stopForeground(true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile var isRunning = false
            private set
        private const val TAG = "CatAssistant"
        private const val CHANNEL_ID = "cat_voice_assistant"
        private const val NOTIFICATION_ID = 7302
        private const val ACTION_STOP = "com.catcpn.air.CAT_STOP_LISTENING"
    }

    init { isRunning = true }
}
