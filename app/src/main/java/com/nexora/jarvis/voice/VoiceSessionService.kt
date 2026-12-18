package com.nexora.jarvis.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nexora.jarvis.MainActivity
import com.nexora.jarvis.ai.AiRuntime
import com.nexora.jarvis.ai.AiTurnResult
import com.nexora.jarvis.ai.FailureCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Explicitly started, visible microphone session. It may continue while the user
 * changes apps or locks the screen, and exposes a persistent notification with Stop.
 * It never starts itself at boot and never silently re-enables listening.
 */
class VoiceSessionService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var aiJob: Job? = null
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var active = false
    private var awake = false
    private var speaking = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        initialiseTts()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopSession()
            ACTION_SPEAK -> {
                val text = intent.getStringExtra(EXTRA_SPEAK_TEXT).orEmpty()
                if (active && text.isNotBlank()) {
                    recognizer?.cancel()
                    speak(text)
                }
            }
            ACTION_START, null -> startSession()
        }
        return START_NOT_STICKY
    }

    private fun startSession() {
        if (active) {
            startListening()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED) {
            emit("MICROPHONE PERMISSION REQUIRED", "STANDBY", false)
            stopSelf()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            emit("SPEECH RECOGNITION UNAVAILABLE", "ERROR", false)
            stopSelf()
            return
        }

        startForeground(NOTIFICATION_ID, buildNotification("Starting voice session…"))
        active = true
        awake = false
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ACTIVE, true).apply()
        emit("VOICE SESSION ACTIVE · SAY “HEY JARVIS”", "LISTENING", true)
        createRecognizer()
        startListening()
    }

    private fun createRecognizer() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { speech ->
            speech.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    emit(if (awake) "JARVIS AWAKE · LISTENING" else "LISTENING FOR “HEY JARVIS”", "LISTENING", true)
                }
                override fun onBeginningOfSpeech() = emit("HEARING YOU…", "LISTENING", true)
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = emit("PROCESSING SPEECH…", "THINKING", true)
                override fun onError(error: Int) {
                    if (active && !speaking) scheduleRestart(900)
                }
                override fun onResults(results: Bundle?) {
                    if (!active) return
                    val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (phrase.isNotBlank()) processPhrase(phrase) else scheduleRestart()
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
    }

    private fun startListening() {
        if (!active || speaking) return
        val speech = recognizer ?: return
        try {
            val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            speech.startListening(request)
        } catch (_: Exception) {
            scheduleRestart(1200)
        }
    }

    private fun processPhrase(phrase: String) {
        emit("HEARD: $phrase", if (awake) "THINKING" else "LISTENING", true, phrase)
        val wake = Regex("^(hey\\s+)?jarvis[,.! ]*", RegexOption.IGNORE_CASE).find(phrase)
        if (wake != null) {
            awake = true
            val command = phrase.substring(wake.range.last + 1).trim()
            if (command.isEmpty()) {
                speak("I'm here. What do you need?")
            } else handleCommand(command)
        } else if (awake) {
            handleCommand(phrase)
        } else {
            scheduleRestart()
        }
    }

    private fun handleCommand(command: String) {
        when {
            command.equals("stop listening", true) || command.equals("go to standby", true) -> {
                speak("Voice session stopped.")
                handler.postDelayed({ stopSession() }, 450)
            }
            command.equals("stop speaking", true) || command.equals("mute voice", true) -> {
                tts?.stop()
                speaking = false
                emit("VOICE OUTPUT MUTED", "LISTENING", true)
                scheduleRestart()
            }
            else -> {
                aiJob?.cancel()
                emit("JARVIS THINKING…", "THINKING", true, command)
                aiJob = serviceScope.launch {
                    when (val result = AiRuntime.send(applicationContext, command)) {
                        is AiTurnResult.Success -> {
                            emit("JARVIS RESPONSE READY", "SPEAKING", true, reply = result.response.text)
                            speak(result.response.text)
                        }
                        AiTurnResult.ProviderNotConfigured -> {
                            emit("AI SETUP REQUIRED", "ERROR", true, reply = "AI backend is not configured. Open JARVIS and use Configure AI Backend to connect it.")
                            speak("The AI backend is not configured. Open JARVIS and use Configure AI Backend to connect it.")
                        }
                        is AiTurnResult.ProviderFailure -> {
                            val message = when (result.category) {
                                FailureCategory.NETWORK -> "Network unavailable. Local JARVIS functions remain active."
                                FailureCategory.AUTHENTICATION -> "Backend authentication failed. Check the saved access token in JARVIS."
                                FailureCategory.RATE_LIMIT -> "The AI request limit has been reached. Please wait before trying again."
                                FailureCategory.SERVER -> "The AI service is temporarily unavailable."
                                FailureCategory.UNKNOWN -> "I could not complete that request."
                            }
                            emit("AI REQUEST FAILED", "ERROR", true, reply = message)
                            speak(message)
                        }
                        else -> {
                            emit("AI REQUEST COULD NOT BE PROCESSED", "ERROR", true)
                            speak("I could not process that request.")
                        }
                    }
                }
            }
        }
    }

    private fun initialiseTts() {
        tts = TextToSpeech(this) { result ->
            if (result == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        speaking = true
                        emit("JARVIS SPEAKING", "SPEAKING", active)
                    }
                    override fun onDone(utteranceId: String?) {
                        speaking = false
                        if (active) {
                            emit("LISTENING FOR YOUR NEXT COMMAND", "LISTENING", true)
                            scheduleRestart(250)
                        }
                    }
                    @Deprecated("Required by TextToSpeech")
                    override fun onError(utteranceId: String?) {
                        speaking = false
                        emit("SPEECH OUTPUT ERROR", "ERROR", active)
                        scheduleRestart()
                    }
                })
            } else emit("TEXT-TO-SPEECH UNAVAILABLE", "ERROR", active)
        }
    }

    private fun speak(message: String) {
        val engine = tts
        if (engine == null) {
            emit("VOICE OUTPUT NOT READY", "ERROR", active)
            scheduleRestart()
            return
        }
        val result = engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis_voice_reply")
        if (result == TextToSpeech.ERROR) scheduleRestart()
    }

    private fun scheduleRestart(delay: Long = 500) {
        if (active) handler.postDelayed({ startListening() }, delay)
    }

    private fun stopSession() {
        if (!active) {
            stopSelf()
            return
        }
        active = false
        awake = false
        speaking = false
        handler.removeCallbacksAndMessages(null)
        aiJob?.cancel()
        aiJob = null
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ACTIVE, false).apply()
        emit("VOICE STANDBY", "STANDBY", false)
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        stopSelf()
    }

    private fun emit(status: String, avatar: String, listening: Boolean, recognised: String = "", reply: String = "") {
        val event = Intent(ACTION_EVENT).setPackage(packageName)
            .putExtra(EXTRA_STATUS, status)
            .putExtra(EXTRA_AVATAR, avatar)
            .putExtra(EXTRA_ACTIVE, listening)
            .putExtra(EXTRA_RECOGNISED, recognised)
            .putExtra(EXTRA_REPLY, reply)
        sendBroadcast(event)
        if (active) {
            val detail = if (avatar == "SPEAKING") "JARVIS is speaking · tap Stop to end" else "Microphone session active · tap Stop to end"
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(detail))
        }
    }

    private fun createNotificationChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "JARVIS Voice Session", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Visible controls while JARVIS voice recognition is active"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
    }

    private fun buildNotification(detail: String): Notification {
        val open = PendingIntent.getActivity(
            this, 8201, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 8202, Intent(this, VoiceSessionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARVIS · Voice active")
            .setContentText(detail)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_pause, "STOP LISTENING", stop)
            .build()
    }

    override fun onDestroy() {
        active = false
        handler.removeCallbacksAndMessages(null)
        aiJob?.cancel()
        serviceScope.cancel()
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ACTIVE, false).apply()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.nexora.jarvis.voice.START"
        const val ACTION_STOP = "com.nexora.jarvis.voice.STOP"
        const val ACTION_SPEAK = "com.nexora.jarvis.voice.SPEAK"
        const val EXTRA_SPEAK_TEXT = "voice_speak_text"
        const val ACTION_EVENT = "com.nexora.jarvis.voice.EVENT"
        const val EXTRA_STATUS = "voice_status"
        const val EXTRA_AVATAR = "voice_avatar"
        const val EXTRA_ACTIVE = "voice_active"
        const val EXTRA_RECOGNISED = "voice_recognised"
        const val EXTRA_REPLY = "voice_reply"
        const val PREFS = "jarvis_voice"
        const val KEY_ACTIVE = "voice_active"
        private const val CHANNEL_ID = "jarvis_voice_session"
        private const val NOTIFICATION_ID = 8200
    }
}
