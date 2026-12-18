package com.nexora.jarvis

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.nexora.jarvis.focus.FocusGuardianService
import com.nexora.jarvis.ui.HologramMentor
import com.nexora.jarvis.ui.JarvisTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var holdFastSummary by mutableStateOf("Not connected · tap SYNC")
    private var holdFastActive by mutableStateOf(false)
    private var usageAccessGranted by mutableStateOf(false)

    private var voiceStatus by mutableStateOf("VOICE STANDBY")
    private var voiceReply by mutableStateOf("Systems online. Say “Hey Jarvis” after starting voice.")
    private var lastHeard by mutableStateOf("")
    private var avatarState by mutableStateOf("STANDBY")
    private var voiceSessionActive = false
    private var avatarAwake = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val microphonePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) beginVoiceSession()
        else {
            voiceStatus = "MICROPHONE PERMISSION DENIED"
            voiceReply = "Microphone access is off. You can continue using text."
            avatarState = "STANDBY"
        }
    }

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) ==
            AppOpsManager.MODE_ALLOWED
    }

    override fun onResume() {
        super.onResume()
        usageAccessGranted = hasUsageAccess()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initialiseSpeech()
        setContent {
            JarvisTheme {
                var guardianActive by remember { mutableStateOf(false) }
                var draft by remember { mutableStateOf("") }
                Surface(Modifier.fillMaxSize(), color = Color(0xFF050A13)) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("J.A.R.V.I.S.", color = Color(0xFF7DEBFF), style = MaterialTheme.typography.headlineMedium)
                            Text("PERSONAL AI MENTOR  •  VOICE + TEXT", color = Color(0xFF7896A8), style = MaterialTheme.typography.labelSmall)
                        }
                        HologramMentor(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            state = avatarState
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(voiceStatus, color = Color(0xFF7DEBFF), style = MaterialTheme.typography.labelMedium)
                            Text(voiceReply, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                            if (lastHeard.isNotBlank()) {
                                Text("HEARD: $lastHeard", color = Color(0xFF91AABD), style = MaterialTheme.typography.labelSmall)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = { requestVoiceAccessOrStart() },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087F9C))
                                ) { Text(if (voiceSessionActive) "LISTENING · STOP" else "TALK TO JARVIS") }
                                OutlinedButton(onClick = { stopVoiceSession() }) { Text("MUTE") }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = draft,
                                    onValueChange = { draft = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    label = { Text("Message JARVIS") }
                                )
                                Spacer(Modifier.width(8.dp))
                                Button(onClick = {
                                    val text = draft.trim()
                                    if (text.isNotEmpty()) {
                                        handleTextCommand(text)
                                        draft = ""
                                    }
                                }) { Text("SEND") }
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (!hasUsageAccess()) {
                                        voiceReply = "Enable Usage Access for JARVIS, return here, then activate again."
                                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                    } else if (Build.VERSION.SDK_INT >= 33 &&
                                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                        voiceReply = "Allow notifications, then tap ACTIVATE JARVIS again."
                                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
                                    } else {
                                        val serviceIntent = Intent(this@MainActivity, FocusGuardianService::class.java)
                                        if (!guardianActive) {
                                            ContextCompat.startForegroundService(this@MainActivity, serviceIntent)
                                            voiceReply = "Guardian active. Local app monitoring is running."
                                        } else {
                                            getSharedPreferences(GUARDIAN_PREFS, Context.MODE_PRIVATE)
                                                .edit().putBoolean(GUARDIAN_ENABLED, false).apply()
                                            stopService(serviceIntent)
                                            voiceReply = "Guardian paused by user."
                                        }
                                        guardianActive = !guardianActive
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16465A))
                            ) { Text(if (guardianActive) "PAUSE GUARDIAN" else "ACTIVATE GUARDIAN") }
                            Text(
                                if (usageAccessGranted) "USAGE ACCESS · ENABLED" else "USAGE ACCESS · REQUIRED",
                                color = if (usageAccessGranted) Color(0xFF79E6B0) else Color(0xFFFFB45F),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Spacer(Modifier.height(6.dp))
                            Text("HOLD FAST LINK", color = Color(0xFF7DEBFF), style = MaterialTheme.typography.labelLarge)
                            Text(holdFastSummary, color = Color.White, style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { syncHoldFast() }) { Text("SYNC STATUS") }
                                OutlinedButton(onClick = { requestHoldFastIntervention() }) { Text("TEST MENTOR NUDGE") }
                            }
                            Text("Microphone is active only during a visible, user-started listening session.", color = Color(0xFF607889), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }

    private fun initialiseSpeech() {
        textToSpeech = TextToSpeech(this) { result ->
            if (result == TextToSpeech.SUCCESS) {
                textToSpeech?.language = Locale.getDefault()
                textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        runOnUiThread { avatarState = "SPEAKING"; voiceStatus = "JARVIS SPEAKING" }
                    }
                    override fun onDone(utteranceId: String?) {
                        runOnUiThread {
                            if (voiceSessionActive) {
                                avatarState = "LISTENING"
                                voiceStatus = "LISTENING · SAY “HEY JARVIS”"
                                scheduleListeningRestart()
                            } else avatarState = "STANDBY"
                        }
                    }
                    @Deprecated("Required by TextToSpeech")
                    override fun onError(utteranceId: String?) {
                        runOnUiThread { voiceStatus = "SPEECH OUTPUT ERROR" }
                    }
                })
            } else {
                voiceStatus = "TEXT-TO-SPEECH UNAVAILABLE"
            }
        }
    }

    private fun requestVoiceAccessOrStart() {
        if (voiceSessionActive) {
            stopVoiceSession()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED) beginVoiceSession()
        else microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun beginVoiceSession() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            voiceStatus = "SPEECH RECOGNITION UNAVAILABLE"
            voiceReply = "This device has no available Android speech recognition service. Text chat remains available."
            return
        }
        voiceSessionActive = true
        avatarAwake = false
        avatarState = "LISTENING"
        voiceStatus = "LISTENING · SAY “HEY JARVIS”"
        voiceReply = "Listening has started. Say “Hey Jarvis” to wake the humanoid."
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).also { recognizer ->
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    voiceStatus = if (avatarAwake) "JARVIS AWAKE · LISTENING" else "LISTENING FOR WAKE PHRASE"
                }
                override fun onBeginningOfSpeech() { voiceStatus = "HEARING YOU…" }
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { voiceStatus = "PROCESSING SPEECH…" }
                override fun onError(error: Int) {
                    if (!voiceSessionActive) return
                    voiceStatus = "RECONNECTING MICROPHONE…"
                    scheduleListeningRestart(850)
                }
                override fun onResults(results: Bundle?) {
                    val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()?.trim().orEmpty()
                    if (phrase.isNotBlank()) processRecognisedPhrase(phrase)
                    else scheduleListeningRestart()
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
        startListening()
    }

    private fun startListening() {
        if (!voiceSessionActive) return
        val recognizer = speechRecognizer ?: return
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            recognizer.startListening(intent)
        } catch (_: Exception) {
            voiceStatus = "COULD NOT START SPEECH RECOGNITION"
            scheduleListeningRestart(1200)
        }
    }

    private fun processRecognisedPhrase(phrase: String) {
        lastHeard = phrase
        val wakePattern = Regex("^(hey\\s+)?jarvis[,.! ]*", RegexOption.IGNORE_CASE)
        val wakeMatch = wakePattern.find(phrase)
        if (wakeMatch != null) {
            avatarAwake = true
            avatarState = "LISTENING"
            val command = phrase.substring(wakeMatch.range.last + 1).trim()
            if (command.isEmpty()) {
                voiceReply = "I'm here. What do you need?"
                speakReply(voiceReply)
            } else handleTextCommand(command, speak = true)
        } else if (avatarAwake) {
            handleTextCommand(phrase, speak = true)
        } else {
            voiceReply = "Wake phrase not detected. Start with “Hey Jarvis”."
            scheduleListeningRestart()
        }
    }

    private fun handleTextCommand(command: String, speak: Boolean = false) {
        val clean = command.trim()
        if (clean.equals("stop listening", true) || clean.equals("go to standby", true)) {
            if (speak) speakReply("Returning to standby.")
            stopVoiceSession()
            voiceReply = "JARVIS is in standby. Text remains available."
            return
        }
        if (clean.equals("stop speaking", true) || clean.equals("mute voice", true)) {
            textToSpeech?.stop()
            voiceReply = "Voice output muted."
            avatarState = if (voiceSessionActive) "LISTENING" else "STANDBY"
            return
        }
        avatarAwake = true
        avatarState = "THINKING"
        voiceReply = "I received: “$clean”. Voice input and spoken output are being connected. The remote reasoning model is not configured yet, so I will not pretend this is an AI-generated answer."
        if (speak) speakReply(voiceReply)
        else avatarState = "STANDBY"
    }

    private fun speakReply(text: String) {
        val engine = textToSpeech
        if (engine == null) {
            voiceStatus = "VOICE OUTPUT NOT READY"
            return
        }
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
        if (result == TextToSpeech.ERROR) voiceStatus = "SPEECH OUTPUT ERROR"
    }

    private fun scheduleListeningRestart(delay: Long = 500) {
        if (voiceSessionActive) mainHandler.postDelayed({ startListening() }, delay)
    }

    private fun stopVoiceSession() {
        voiceSessionActive = false
        avatarAwake = false
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.cancel()
        textToSpeech?.stop()
        voiceStatus = "VOICE STANDBY"
        avatarState = "STANDBY"
    }

    override fun onDestroy() {
        stopVoiceSession()
        speechRecognizer?.destroy()
        speechRecognizer = null
        textToSpeech?.shutdown()
        textToSpeech = null
        super.onDestroy()
    }

    private fun syncHoldFast() {
        val intent = Intent(ACTION_HOLDFAST_STATUS).setClassName(HOLDFAST_PACKAGE, HOLDFAST_BRIDGE)
        try {
            startActivityForResult(intent, REQUEST_STATUS)
        } catch (_: Exception) {
            holdFastActive = false
            holdFastSummary = "Hold Fast not installed or bridge needs updating."
        }
    }

    private fun requestHoldFastIntervention() {
        val intent = Intent(ACTION_MENTOR_INTERVENTION).setClassName(HOLDFAST_PACKAGE, HOLDFAST_BRIDGE)
            .putExtra(EXTRA_MESSAGE, "Distraction detected. Your JEE mission is still waiting. Close the detour and return to the next question.")
        try {
            startActivityForResult(intent, REQUEST_INTERVENTION)
        } catch (_: Exception) {
            holdFastSummary = "Hold Fast bridge unavailable. JARVIS can still operate locally."
        }
    }

    @Deprecated("Legacy activity result is used for the cross-app companion handshake.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_STATUS) {
            if (resultCode == RESULT_OK && data?.getBooleanExtra(EXTRA_CONNECTED, false) == true) {
                holdFastActive = data.getBooleanExtra(EXTRA_ACTIVE, false)
                val title = data.getStringExtra(EXTRA_TITLE) ?: "Unknown"
                val detail = data.getStringExtra(EXTRA_DETAIL).orEmpty()
                holdFastSummary = if (holdFastActive) "FOCUS ACTIVE · $title · $detail" else "BREAK · $title · $detail"
            } else holdFastSummary = "Hold Fast did not return a status snapshot."
        } else if (requestCode == REQUEST_INTERVENTION && resultCode == RESULT_OK) {
            holdFastSummary = "Mentor intervention delivered to Hold Fast."
        }
    }

    companion object {
        private const val HOLDFAST_PACKAGE = "com.lockin.app"
        private const val HOLDFAST_BRIDGE = "com.lockin.app.JarvisBridgeActivity"
        private const val ACTION_HOLDFAST_STATUS = "com.nexora.jarvis.action.HOLDFAST_STATUS"
        private const val ACTION_MENTOR_INTERVENTION = "com.nexora.jarvis.action.MENTOR_INTERVENTION"
        private const val EXTRA_MESSAGE = "mentor_message"
        private const val EXTRA_CONNECTED = "holdfast_connected"
        private const val EXTRA_ACTIVE = "focus_active"
        private const val EXTRA_TITLE = "focus_title"
        private const val EXTRA_DETAIL = "focus_detail"
        private const val GUARDIAN_PREFS = "jarvis_guardian"
        private const val GUARDIAN_ENABLED = "guardian_enabled"
        private const val REQUEST_STATUS = 7101
        private const val REQUEST_INTERVENTION = 7102
        private const val REQUEST_NOTIFICATIONS = 7103
    }
}
