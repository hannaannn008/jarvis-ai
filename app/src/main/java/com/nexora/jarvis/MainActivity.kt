package com.nexora.jarvis

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    val intent = Intent(this@MainActivity, FocusGuardianService::class.java)
                                    if (!active) {
                                        ContextCompat.startForegroundService(this@MainActivity, intent)
                                        message = "Local guardian started. Hold Fast bridge: not configured."
                                    } else {
                                        stopService(intent)
                                        message = "Guardian paused by user."
                                    }
                                    active = !active
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087F9C))
                            ) {
                                Text(if (active) "PAUSE GUARDIAN" else "ACTIVATE JARVIS")
                            }
                            Text("Owner-controlled • Android-permitted operation", color = Color(0xFF607889), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
