package com.catcpn.air

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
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
        return START_STICKY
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
        if (!isRunning || restarting) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speak("Speech recognition is not available on this phone.")
            return
        }
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { speech ->
                speech.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: android.os.Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) { scheduleRestart(1200L) }
                    override fun onResults(results: android.os.Bundle?) {
                        val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!words.isNullOrBlank()) processRecognizedSpeech(words)
                        scheduleRestart(2600L)
                    }
                    override fun onPartialResults(partialResults: android.os.Bundle?) {}
                    override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
                })
                val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.UK.toLanguageTag())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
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
            command.contains("stop air") || command.contains("stop hand tracking") -> {
                stopService(Intent(this, AirCameraService::class.java))
                speak("Air control stopped.")
            }
            command.contains("hello") || command.contains("how are you") -> speak("Hello. CAT is ready.")
            command.contains("help") || command.contains("what can you do") ->
                speak("I can tell you the time, stop AIR control, and stop listening. More commands will be added.")
            else -> speak("I heard you say $command. That command is not available yet.")
        }
    }

    private fun speak(message: String) {
        if (ttsReady) {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "cat_voice_reply")
            // The recognition cycle is restarted after a short speech-output pause.
        } else {
            Log.i(TAG, message)
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) tts?.language = Locale.UK
    }

    override fun onDestroy() {
        isRunning = false
        mainHandler.removeCallbacksAndMessages(null)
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
