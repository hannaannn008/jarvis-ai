package com.nexora.jarvis

import android.Manifest
import android.app.AppOpsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import com.nexora.jarvis.ai.AiBackendSettings
import com.nexora.jarvis.ai.AiRuntime
import com.nexora.jarvis.ai.LocalDataVault
import com.nexora.jarvis.ai.AiTurnResult
import com.nexora.jarvis.ai.FailureCategory
import com.nexora.jarvis.focus.FocusGuardianService
import com.nexora.jarvis.ui.HologramMentor
import com.nexora.jarvis.ui.JarvisTheme
import com.nexora.jarvis.voice.VoiceSessionService
import com.nexora.jarvis.study.StudyPlanEngine
import com.nexora.jarvis.study.JarvisAction
import com.nexora.jarvis.study.StudyReminderWorker

class MainActivity : ComponentActivity() {
    private var holdFastSummary by mutableStateOf("Not connected · tap SYNC")
    private var holdFastActive by mutableStateOf(false)
    private var holdFastStudySummary by mutableStateOf("Study data not synced yet.")
    private var nexoraRecallSummary by mutableStateOf("Nexora not connected · waiting for today's recall status")
    private var nexoraPerformanceSummary by mutableStateOf("No performance summary shared yet.")
    private var usageAccessGranted by mutableStateOf(false)
    private var voiceStatus by mutableStateOf("VOICE STANDBY")
    private var voiceReply by mutableStateOf("Tap TALK TO JARVIS, then say “Hey Jarvis”.")
    private var lastHeard by mutableStateOf("")
    private var avatarState by mutableStateOf("STANDBY")
    private var voiceSessionActive by mutableStateOf(false)
    private var conversation by mutableStateOf(listOf<String>())
    private var savedMemories by mutableStateOf(listOf<LocalDataVault.Memory>())

    private val voiceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != VoiceSessionService.ACTION_EVENT) return
            voiceStatus = intent.getStringExtra(VoiceSessionService.EXTRA_STATUS) ?: voiceStatus
            avatarState = intent.getStringExtra(VoiceSessionService.EXTRA_AVATAR) ?: avatarState
            voiceSessionActive = intent.getBooleanExtra(VoiceSessionService.EXTRA_ACTIVE, false)
            val reply = intent.getStringExtra(VoiceSessionService.EXTRA_REPLY).orEmpty()
            if (reply.isNotBlank()) {
                voiceReply = reply
                conversation = conversation + "JARVIS: $reply"
            }
            val heard = intent.getStringExtra(VoiceSessionService.EXTRA_RECOGNISED).orEmpty()
            if (heard.isNotBlank()) {
                lastHeard = heard
                if (voiceStatus.startsWith("JARVIS THINKING")) {
                    conversation = conversation + "YOU: $heard"
                }
            }
        }
    }

    private val microphonePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) requestNotificationPermissionOrStart()
        else {
            voiceStatus = "MICROPHONE PERMISSION DENIED"
            voiceReply = "Microphone access is off. Text remains available."
        }
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceService()
        else {
            voiceStatus = "NOTIFICATION PERMISSION REQUIRED"
            voiceReply = "Allow notifications so Android can show the active microphone session and its Stop control."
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
        nexoraRecallSummary = com.nexora.jarvis.focus.NexoraRecallStatusReceiver.promptSummary(this)
            ?: "No valid Nexora recall status received for today."
        nexoraPerformanceSummary = com.nexora.jarvis.focus.NexoraPerformanceSummaryReceiver.promptSummary(this)
            ?: "No performance summary shared yet. Share it from Nexora → Arena → Chapters."
        val liveHoldFast = com.nexora.jarvis.focus.HoldFastStatusReceiver.currentSummary(this)
        if (liveHoldFast != null) {
            holdFastActive = liveHoldFast.active
            holdFastSummary = liveHoldFast.text
        } else {
            holdFastActive = false
            holdFastSummary = "No fresh Hold Fast status · sync the companion app."
        }
        voiceSessionActive = getSharedPreferences(VoiceSessionService.PREFS, MODE_PRIVATE)
            .getBoolean(VoiceSessionService.KEY_ACTIVE, false)
        if (voiceSessionActive) {
            voiceStatus = "VOICE SESSION ACTIVE · AVAILABLE OUTSIDE JARVIS"
            avatarState = "LISTENING"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshLocalData()
        ContextCompat.registerReceiver(
            this,
            voiceReceiver,
            IntentFilter(VoiceSessionService.ACTION_EVENT),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        setContent {
            JarvisTheme {
                var guardianActive by remember { mutableStateOf(false) }
                var draft by remember { mutableStateOf("") }
                var configOpen by remember { mutableStateOf(false) }
                var memoryOpen by remember { mutableStateOf(false) }
                var memoryDraft by remember { mutableStateOf("") }
                var editingMemoryId by remember { mutableStateOf<String?>(null) }
                var shareStudyContext by remember { mutableStateOf(LocalDataVault(this@MainActivity).isStudyContextSharingEnabled()) }
                var reminderOpen by remember { mutableStateOf(false) }
                var planOpen by remember { mutableStateOf(false) }
                var planTitle by remember { mutableStateOf("JEE revision sequence") }
                var planLines by remember { mutableStateOf("15|Revise the next topic\\n60|Solve related PYQs") }
                var reminderTitle by remember { mutableStateOf("Revise the next JEE topic") }
                var reminderDelay by remember { mutableStateOf("30") }
                var endpointDraft by remember { mutableStateOf(AiBackendSettings(this@MainActivity).endpoint()) }
                var tokenDraft by remember { mutableStateOf("") }
                Surface(Modifier.fillMaxSize(), color = Color(0xFF050A13)) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("J.A.R.V.I.S.", color = Color(0xFF7DEBFF), style = MaterialTheme.typography.headlineMedium)
                            Text("STUDY SENTINEL  •  VOICE + TEXT", color = Color(0xFF7896A8), style = MaterialTheme.typography.labelSmall)
                        }
                        HologramMentor(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            state = avatarState
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (conversation.isNotEmpty()) {
                                Text(conversation.takeLast(6).joinToString("\n"), color = Color(0xFFB6D9E8), style = MaterialTheme.typography.bodySmall, maxLines = 6)
                            }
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
                                ) { Text(if (voiceSessionActive) "STOP VOICE SESSION" else "TALK TO JARVIS") }
                                OutlinedButton(onClick = { stopVoiceSession() }) { Text("MUTE / STOP") }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = draft,
                                    onValueChange = { draft = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    label = { Text("Give JARVIS a focus command") }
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
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { reminderOpen = true }) { Text("STUDY REMINDER") }
                                OutlinedButton(onClick = { planOpen = true }) { Text("MULTI-STEP PLAN") }
                                OutlinedButton(onClick = { memoryOpen = true; memoryDraft = ""; editingMemoryId = null; refreshLocalData() }) { Text("MEMORY & HISTORY") }
                                OutlinedButton(onClick = { endpointDraft = AiBackendSettings(this@MainActivity).endpoint(); tokenDraft = ""; configOpen = true }) { Text("CONFIGURE AI BACKEND") }
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (!hasUsageAccess()) {
                                        voiceReply = "Enable Usage Access for JARVIS, return here, then activate again."
                                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                    } else if (Build.VERSION.SDK_INT >= 33 &&
                                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                        voiceReply = "Allow notifications, then tap ACTIVATE GUARDIAN again."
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
                            OutlinedButton(
                                onClick = {
                                    startActivity(Intent(this@MainActivity, com.nexora.jarvis.vision.StudyGuardianActivity::class.java))
                                }
                            ) { Text("YOUTUBE STUDY GUARDIAN") }
                            OutlinedButton(
                                onClick = {
                                    startActivity(Intent(this@MainActivity, com.nexora.jarvis.focus.HologramOverlaySettingsActivity::class.java))
                                }
                            ) { Text("HOLOGRAM SETTINGS") }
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
                                OutlinedButton(onClick = { syncHoldFastStudyContext() }) { Text("SYNC STUDY DATA") }
                                OutlinedButton(onClick = { requestHoldFastIntervention() }) { Text("TEST SENTINEL HANDOFF") }
                            }
                            Text(holdFastStudySummary, color = Color(0xFFB6D9E8), style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp))
                            Text("NEXORA RECALL LINK", color = Color(0xFF7DEBFF), style = MaterialTheme.typography.labelLarge)
                            Text(nexoraRecallSummary, color = Color(0xFFB6D9E8), style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { openNexora() }) { Text("OPEN NEXORA · REFRESH STATUS") }
                            Spacer(Modifier.height(6.dp))
                            Text("NEXORA PERFORMANCE · USER-SHARED", color = Color(0xFF7DEBFF), style = MaterialTheme.typography.labelLarge)
                            Text(nexoraPerformanceSummary, color = Color(0xFFB6D9E8), style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = {
                                com.nexora.jarvis.focus.NexoraPerformanceSummaryReceiver.clear(this@MainActivity)
                                nexoraPerformanceSummary = "No performance summary shared yet."
                            }) { Text("CLEAR SHARED PERFORMANCE DATA") }
                            Text(
                                "Voice is user-started. The notification and Quick Settings tile provide controls outside JARVIS.",
                                color = Color(0xFF607889), style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            if (planOpen) {
                val previewPlan = StudyPlanEngine.parseReminderPlan(planTitle, planLines)
                AlertDialog(
                    onDismissRequest = { planOpen = false },
                    title = { Text("JARVIS · MULTI-STEP PLAN") },
                    text = {
                        Column(
                            modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Create up to five one-time reminders. Each line uses: minutes from now | reminder title. Nothing runs until you approve the exact preview.")
                            OutlinedTextField(value = planTitle, onValueChange = { planTitle = it.take(100) }, label = { Text("Plan name") }, singleLine = true)
                            OutlinedTextField(
                                value = planLines,
                                onValueChange = { planLines = it.take(700) },
                                label = { Text("Steps · one per line") },
                                minLines = 3,
                                maxLines = 5
                            )
                            if (previewPlan == null) {
                                Text("Enter 1–5 valid steps. Delay must be 1–10080 minutes.")
                            } else {
                                Text("PREVIEW · ${previewPlan.steps.size} STEPS")
                                previewPlan.steps.forEachIndexed { index, step ->
                                    val action = step.action as JarvisAction.ScheduleReminder
                                    Text("${index + 1}. In ${action.delayMinutes} min: ${action.title}")
                                }
                            }
                            Text("Only local reminders are supported. No Hold Fast task or focus setting is changed.")
                        }
                    },
                    confirmButton = {
                        Button(enabled = previewPlan != null, onClick = {
                            val plan = previewPlan
                            if (plan != null && Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                voiceReply = "Enable JARVIS notifications in Android Settings, then approve the plan again."
                                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                            } else if (plan != null) {
                                val digest = StudyPlanEngine.approvalDigest(plan)
                                val result = StudyPlanEngine.execute(plan, digest) { action ->
                                    when (action) {
                                        is JarvisAction.ScheduleReminder ->
                                            StudyReminderWorker.schedule(this@MainActivity, action.title, action.delayMinutes) != null
                                    }
                                }
                                LocalDataVault(this@MainActivity).appendActionAudit(plan.title, result.status.name, result.completedSteps)
                                voiceReply = result.message + " Completed: ${result.completedSteps}/${plan.steps.size}."
                                planOpen = false
                            }
                        }) { Text("APPROVE & EXECUTE PLAN") }
                    },
                    dismissButton = { TextButton(onClick = { planOpen = false }) { Text("CANCEL") } }
                )
            }
            if (reminderOpen) {
                AlertDialog(
                    onDismissRequest = { reminderOpen = false },
                    title = { Text("JARVIS · STUDY REMINDER") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("This creates a one-time local notification. Nothing is scheduled until you confirm.")
                            OutlinedTextField(value = reminderTitle, onValueChange = { reminderTitle = it.take(100) }, label = { Text("Reminder") }, singleLine = true)
                            OutlinedTextField(value = reminderDelay, onValueChange = { reminderDelay = it.filter(Char::isDigit).take(5) }, label = { Text("Minutes from now (1–10080)") }, singleLine = true)
                            TextButton(onClick = {
                                StudyReminderWorker.cancelAll(this@MainActivity)
                                voiceReply = "Pending JARVIS study reminders cancelled."
                            }) { Text("CANCEL ALL PENDING REMINDERS") }
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            val delay = reminderDelay.toLongOrNull()
                            if (Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                voiceReply = "Enable JARVIS notifications in Android Settings, then schedule again."
                                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                            } else if (delay == null || StudyReminderWorker.schedule(this@MainActivity, reminderTitle, delay) == null) {
                                voiceReply = "Reminder not scheduled. Enter a title and a delay from 1 to 10080 minutes."
                            } else {
                                voiceReply = "Study reminder scheduled locally."
                                reminderOpen = false
                            }
                        }) { Text("CONFIRM & SCHEDULE") }
                    },
                    dismissButton = { TextButton(onClick = { reminderOpen = false }) { Text("CANCEL") } }
                )
            }
            if (memoryOpen) {
                AlertDialog(
                    onDismissRequest = { memoryOpen = false },
                    title = { Text("JARVIS · PRIVATE MEMORY") },
                    text = {
                        Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Saved locally on this device with Android Keystore encryption. These notes are included as context in AI requests. Do not save passwords or sensitive details.")
                            OutlinedTextField(
                                value = memoryDraft,
                                onValueChange = { memoryDraft = it.take(LocalDataVault.MAX_MEMORY_CHARS) },
                                label = { Text(if (editingMemoryId == null) "Add a learner note" else "Edit learner note") },
                                supportingText = { Text(memoryDraft.length.toString() + "/" + LocalDataVault.MAX_MEMORY_CHARS) }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    val vault = LocalDataVault(this@MainActivity)
                                    val ok = if (editingMemoryId == null) vault.addMemory(memoryDraft) != null
                                             else vault.updateMemory(editingMemoryId!!, memoryDraft)
                                    if (ok) { memoryDraft = ""; editingMemoryId = null; refreshLocalData() }
                                    else voiceReply = "Memory was not saved. Check for an empty, duplicate or full memory list."
                                }, enabled = memoryDraft.isNotBlank()) { Text(if (editingMemoryId == null) "ADD NOTE" else "SAVE EDIT") }
                                TextButton(onClick = { memoryDraft = ""; editingMemoryId = null }) { Text("CANCEL EDIT") }
                            }
                            Text("SAVED NOTES · " + savedMemories.size + "/" + LocalDataVault.MAX_MEMORIES)
                            savedMemories.forEach { item ->
                                Column {
                                    Text(item.text, style = MaterialTheme.typography.bodySmall)
                                    Row {
                                        TextButton(onClick = { editingMemoryId = item.id; memoryDraft = item.text }) { Text("EDIT") }
                                        TextButton(onClick = { LocalDataVault(this@MainActivity).deleteMemory(item.id); refreshLocalData() }) { Text("DELETE") }
                                    }
                                }
                            }
                            Divider()
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = shareStudyContext,
                                    onCheckedChange = {
                                        shareStudyContext = it
                                        LocalDataVault(this@MainActivity).setStudyContextSharingEnabled(it)
                                    }
                                )
                                Text("Allow recent Hold Fast study data in AI requests")
                            }
                            Text("Off by default. When enabled, a synced snapshot may be sent with your next AI question for up to 12 hours.")
                            TextButton(onClick = {
                                LocalDataVault(this@MainActivity).clearStudyContext()
                                LocalDataVault(this@MainActivity).setStudyContextSharingEnabled(false)
                                shareStudyContext = false
                                holdFastStudySummary = "Saved Hold Fast context cleared."
                            }) { Text("CLEAR SYNCED STUDY DATA") }
                            Text("RECENT ACTION HISTORY")
                            LocalDataVault(this@MainActivity).recentActionAudit().forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                            if (LocalDataVault(this@MainActivity).recentActionAudit().isEmpty()) Text("No approved plan executions recorded.")
                            Text("Conversation history: " + conversation.size + " displayed entries")
                            TextButton(onClick = {
                                lifecycleScope.launch {
                                    AiRuntime.clearHistory(this@MainActivity)
                                    conversation = emptyList()
                                    voiceReply = "Conversation history cleared from this device."
                                }
                            }) { Text("DELETE CONVERSATION HISTORY") }
                        }
                    },
                    confirmButton = { TextButton(onClick = { memoryOpen = false }) { Text("DONE") } }
                )
            }
            if (configOpen) {
                AlertDialog(
                    onDismissRequest = { configOpen = false },
                    title = { Text("Secure AI backend") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = endpointDraft, onValueChange = { endpointDraft = it }, label = { Text("Worker HTTPS URL") }, singleLine = true)
                            OutlinedTextField(value = tokenDraft, onValueChange = { tokenDraft = it }, label = { Text("Worker access token") }, singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                            Text("The token is encrypted with Android Keystore on this device. Never share it.", style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            try {
                                AiBackendSettings(this@MainActivity).save(endpointDraft, tokenDraft)
                                tokenDraft = ""
                                configOpen = false
                                voiceStatus = "AI BACKEND CONFIGURED"
                                voiceReply = "Backend settings saved securely on this device."
                            } catch (error: Exception) {
                                voiceStatus = "AI CONFIGURATION ERROR"
                                voiceReply = error.message ?: "Check the HTTPS URL and access token."
                            }
                        }) { Text("SAVE") }
                    },
                    dismissButton = { TextButton(onClick = { configOpen = false }) { Text("CANCEL") } }
                )
            }
            }
        }
    }

    private fun refreshLocalData() {
        val vault = LocalDataVault(this)
        savedMemories = vault.memories()
        conversation = vault.loadConversation().map {
            (if (it.role == com.nexora.jarvis.ai.AiRole.USER) "YOU: " else "JARVIS: ") + it.content
        }
    }

    private fun requestVoiceAccessOrStart() {
        if (voiceSessionActive) {
            stopVoiceSession()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        } else requestNotificationPermissionOrStart()
    }

    private fun requestNotificationPermissionOrStart() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else startVoiceService()
    }

    private fun startVoiceService() {
        val intent = Intent(this, VoiceSessionService::class.java).setAction(VoiceSessionService.ACTION_START)
        try {
            ContextCompat.startForegroundService(this, intent)
            voiceStatus = "STARTING VISIBLE VOICE SESSION…"
            voiceReply = "JARVIS voice can remain available while you switch apps or lock the screen. Use the notification Stop action to end it."
        } catch (_: Exception) {
            voiceStatus = "VOICE SESSION COULD NOT START"
            voiceReply = "Android prevented the microphone service from starting. Open JARVIS and try again."
        }
    }

    private fun stopVoiceSession() {
        startService(Intent(this, VoiceSessionService::class.java).setAction(VoiceSessionService.ACTION_STOP))
        voiceSessionActive = false
        voiceStatus = "VOICE STANDBY"
        avatarState = "STANDBY"
    }

    private fun handleTextCommand(command: String) {
        val clean = command.trim()
        if (clean.isEmpty()) return
        conversation = conversation + "YOU: $clean"
        voiceStatus = "JARVIS THINKING…"
        voiceReply = "Processing your message."
        avatarState = "THINKING"
        lifecycleScope.launch {
            when (val result = AiRuntime.send(applicationContext, clean)) {
                is AiTurnResult.Success -> {
                    conversation = conversation + "JARVIS: ${result.response.text}"
                    voiceReply = result.response.text
                    voiceStatus = "RESPONSE READY"
                    avatarState = "STANDBY"
                    if (voiceSessionActive) {
                        startService(
                            Intent(this@MainActivity, VoiceSessionService::class.java)
                                .setAction(VoiceSessionService.ACTION_SPEAK)
                                .putExtra(VoiceSessionService.EXTRA_SPEAK_TEXT, result.response.text)
                        )
                    }
                }
                AiTurnResult.ProviderNotConfigured -> {
                    voiceReply = "AI backend is not configured. Open CONFIGURE AI BACKEND and enter your Worker URL and access token."
                    voiceStatus = "AI SETUP REQUIRED"
                    avatarState = "ERROR"
                }
                is AiTurnResult.ProviderFailure -> {
                    voiceReply = when (result.category) {
                        FailureCategory.NETWORK -> "Network unavailable. Your local JARVIS controls remain available. Try again when connected."
                        FailureCategory.AUTHENTICATION -> "Backend authentication failed. Check the saved Worker access token."
                        FailureCategory.RATE_LIMIT -> "The backend rate limit has been reached. Wait before retrying."
                        FailureCategory.SERVER -> "The AI service is temporarily unavailable. Try again later."
                        FailureCategory.UNKNOWN -> "JARVIS could not complete that request."
                    }
                    conversation = conversation + "JARVIS: $voiceReply"
                    voiceStatus = "AI REQUEST FAILED"
                    avatarState = "ERROR"
                }
                else -> {
                    voiceReply = "The message could not be processed."
                    voiceStatus = "AI REQUEST FAILED"
                    avatarState = "ERROR"
                }
            }
        }
    }

    private fun openNexora() {
        val launch = packageManager.getLaunchIntentForPackage("com.jeememory.recall")
        if (launch == null) {
            voiceReply = "Nexora is not installed. Install the matching Nexora build to connect recall tracking."
            return
        }
        startActivity(launch)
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

    private fun syncHoldFastStudyContext() {
        val intent = Intent(ACTION_HOLDFAST_STUDY_CONTEXT)
            .setClassName(HOLDFAST_PACKAGE, HOLDFAST_BRIDGE)
        try {
            startActivityForResult(intent, REQUEST_STUDY_CONTEXT)
            holdFastStudySummary = "Requesting a read-only timetable, mission and progress snapshot…"
        } catch (_: Exception) {
            holdFastStudySummary = "Study-data bridge unavailable. Update Hold Fast to the companion bridge release."
        }
    }

    private fun requestHoldFastIntervention() {
        val intent = Intent(ACTION_MENTOR_INTERVENTION).setClassName(HOLDFAST_PACKAGE, HOLDFAST_BRIDGE)
            .putExtra(EXTRA_MESSAGE, "Distraction detected during your study plan. Return to the active Hold Fast mission now.")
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
                getSharedPreferences("jarvis_holdfast_status", Context.MODE_PRIVATE).edit()
                    .putBoolean("focus_active", holdFastActive)
                    .putLong("checked_at_ms", System.currentTimeMillis())
                    .apply()
            } else {
                holdFastActive = false
                getSharedPreferences("jarvis_holdfast_status", Context.MODE_PRIVATE).edit()
                    .putBoolean("focus_active", false)
                    .putLong("checked_at_ms", 0L)
                    .apply()
                holdFastSummary = "Hold Fast did not return a status snapshot."
            }
        } else if (requestCode == REQUEST_STUDY_CONTEXT) {
            val payload = data?.getStringExtra(EXTRA_STUDY_CONTEXT_JSON)
            if (resultCode == RESULT_OK && !payload.isNullOrBlank()) {
                try {
                    val root = JSONObject(payload)
                    LocalDataVault(this@MainActivity).saveStudyContext(root)
                    val timetable = root.optJSONObject("timetable") ?: JSONObject()
                    val progress = root.optJSONObject("progress") ?: JSONObject()
                    val missions = root.optJSONArray("missions")
                    val missionCount = missions?.length() ?: 0
                    val dayType = timetable.optString("day_type", "unknown")
                    val focusSessions = progress.optLong("completed_focus_sessions_today")
                    val focusMinutes = progress.optLong("focus_seconds_today") / 60
                    val missionTitles = (0 until minOf(missionCount, 3)).mapNotNull { i ->
                        missions?.optJSONObject(i)?.optString("title")?.takeIf { it.isNotBlank() }
                    }
                    holdFastStudySummary = buildString {
                        append("VERIFIED HOLD FAST SNAPSHOT · ")
                        append(dayType.uppercase())
                        append(" DAY · ")
                        append("$missionCount open missions · ")
                        append("$focusSessions completed focus sessions · ")
                        append("$focusMinutes focus minutes today")
                        if (missionTitles.isNotEmpty()) append("\nNext missions: " + missionTitles.joinToString(" • "))
                    }
                } catch (_: Exception) {
                    holdFastStudySummary = "Hold Fast returned an unreadable study snapshot."
                }
            } else {
                holdFastStudySummary = "Study context unavailable. Update Hold Fast if its bridge is older."
            }
        } else if (requestCode == REQUEST_INTERVENTION && resultCode == RESULT_OK) {
            holdFastSummary = "Mentor intervention delivered to Hold Fast."
        }
    }

    override fun onDestroy() {
        try { unregisterReceiver(voiceReceiver) } catch (_: IllegalArgumentException) { }
        super.onDestroy()
    }

    companion object {
        private const val HOLDFAST_PACKAGE = "com.lockin.app"
        private const val HOLDFAST_BRIDGE = "com.lockin.app.JarvisBridgeActivity"
        private const val ACTION_HOLDFAST_STATUS = "com.nexora.jarvis.action.HOLDFAST_STATUS"
        private const val ACTION_HOLDFAST_STUDY_CONTEXT = "com.nexora.jarvis.action.STUDY_CONTEXT"
        private const val ACTION_MENTOR_INTERVENTION = "com.nexora.jarvis.action.MENTOR_INTERVENTION"
        private const val EXTRA_MESSAGE = "mentor_message"
        private const val EXTRA_CONNECTED = "holdfast_connected"
        private const val EXTRA_ACTIVE = "focus_active"
        private const val EXTRA_TITLE = "focus_title"
        private const val EXTRA_DETAIL = "focus_detail"
        private const val EXTRA_STUDY_CONTEXT_JSON = "study_context_json"
        private const val GUARDIAN_PREFS = "jarvis_guardian"
        private const val GUARDIAN_ENABLED = "guardian_enabled"
        private const val REQUEST_STATUS = 7101
        private const val REQUEST_STUDY_CONTEXT = 7104
        private const val REQUEST_INTERVENTION = 7102
        private const val REQUEST_NOTIFICATIONS = 7103
    }
}
