package com.nexora.jarvis

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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

class MainActivity : ComponentActivity() {
    private var holdFastSummary by mutableStateOf("Not connected · tap SYNC")
    private var holdFastActive by mutableStateOf(false)
    private var usageAccessGranted by mutableStateOf(false)

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            packageName
        ) == AppOpsManager.MODE_ALLOWED
    }

    override fun onResume() {
        super.onResume()
        usageAccessGranted = hasUsageAccess()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                var active by remember { mutableStateOf(false) }
                var message by remember { mutableStateOf("Systems online. What is today's mission?") }
                Surface(Modifier.fillMaxSize(), color = Color(0xFF050A13)) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("J.A.R.V.I.S.", color = Color(0xFF7DEBFF), style = MaterialTheme.typography.headlineMedium)
                            Text("PERSONAL AI MENTOR  •  LOCAL CORE", color = Color(0xFF7896A8), style = MaterialTheme.typography.labelSmall)
                        }
                        HologramMentor(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            state = if (active) "GUARDING" else "STANDBY"
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(message, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    if (!hasUsageAccess()) {
                                        message = "Enable Usage Access for JARVIS, return here, then activate again."
                                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                    } else if (Build.VERSION.SDK_INT >= 33 &&
                                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                        message = "Allow notifications, then tap ACTIVATE JARVIS again."
                                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
                                    } else {
                                        val serviceIntent = Intent(this@MainActivity, FocusGuardianService::class.java)
                                        if (!active) {
                                            ContextCompat.startForegroundService(this@MainActivity, serviceIntent)
                                            message = "Guardian active. Local app monitoring is running."
                                        } else {
                                            getSharedPreferences(GUARDIAN_PREFS, Context.MODE_PRIVATE)
                                                .edit().putBoolean(GUARDIAN_ENABLED, false).apply()
                                            stopService(serviceIntent)
                                            message = "Guardian paused by user."
                                        }
                                        active = !active
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087F9C))
                            ) {
                                Text(if (active) "PAUSE GUARDIAN" else "ACTIVATE JARVIS")
                            }
                            Text(
                                if (usageAccessGranted) "USAGE ACCESS · ENABLED" else "USAGE ACCESS · REQUIRED",
                                color = if (usageAccessGranted) Color(0xFF79E6B0) else Color(0xFFFFB45F),
                                style = MaterialTheme.typography.labelSmall
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("HOLD FAST LINK", color = Color(0xFF7DEBFF), style = MaterialTheme.typography.labelLarge)
                            Text(holdFastSummary, color = Color.White, style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { syncHoldFast() }) { Text("SYNC STATUS") }
                                OutlinedButton(onClick = { requestHoldFastIntervention() }) { Text("TEST MENTOR NUDGE") }
                            }
                            Text("Owner-controlled • Android-permitted operation", color = Color(0xFF607889), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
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
            } else {
                holdFastSummary = "Hold Fast did not return a status snapshot."
            }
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
