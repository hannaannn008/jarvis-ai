package com.nexora.jarvis.vision

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.nexora.jarvis.ui.JarvisTheme

class StudyGuardianActivity : ComponentActivity() {
    private var status by mutableStateOf("Monitoring is off.")
    private var monitoringActive by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        monitoringActive = getSharedPreferences(StudyGuardianService.PREFS, MODE_PRIVATE)
            .getBoolean(StudyGuardianService.KEY_RUNNING, false)
        if (monitoringActive) status = "Monitoring is active. Open YouTube for lecture checks."
    }
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) requestNotificationsAndStart()
        else status = "Camera permission denied. Monitoring remains off."
    }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startMonitoring()
        else status = "Notification permission is required for a visible Stop control."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("YOUTUBE STUDY GUARDIAN", style = MaterialTheme.typography.headlineSmall)
                        Text("JARVIS checks for possible drowsiness during a YouTube lecture. After about 12 minutes without a YouTube interaction event, it opens the front camera for a brief on-device check.")
                        Text("Camera checks last about 8 seconds. Images are processed on this device and discarded. No face images or video are saved or uploaded.")
                        Text("The camera cannot reliably determine confusion, understanding, or whether you are lying down. Head angle and eye cues are only rough indicators; an unclear sample produces no conclusion.")
                        Text("Monitoring is visible through an ongoing notification. Use STOP MONITORING at any time. Camera use starts only after you tap Start.")
                        Text(status, color = MaterialTheme.colorScheme.secondary)
                        Button(onClick = { beginSetup() }, enabled = !monitoringActive) {
                            Text(if (monitoringActive) "MONITORING ACTIVE" else "START STUDY MONITORING")
                        }
                        OutlinedButton(onClick = { stopMonitoring(); finish() }) { Text("STOP & CLOSE") }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }

    private fun beginSetup() {
        if (!hasUsageAccess()) {
            status = "Enable Usage Access for JARVIS, then return here and tap Start again."
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraPermission.launch(Manifest.permission.CAMERA)
            return
        }
        requestNotificationsAndStart()
    }

    private fun requestNotificationsAndStart() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else startMonitoring()
    }

    private fun startMonitoring() {
        try {
            ContextCompat.startForegroundService(this, Intent(this, StudyGuardianService::class.java))
            monitoringActive = true
            status = "Study Guardian started. Open YouTube; checks run only during YouTube foreground use."
        } catch (_: Exception) {
            status = "Android could not start monitoring. Keep this screen open and try again."
        }
    }

    private fun stopMonitoring() {
        stopService(Intent(this, StudyGuardianService::class.java))
        getSharedPreferences(StudyGuardianService.PREFS, MODE_PRIVATE).edit()
            .putBoolean(StudyGuardianService.KEY_RUNNING, false).apply()
        monitoringActive = false
        status = "Monitoring stopped."
    }

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
    }
}
