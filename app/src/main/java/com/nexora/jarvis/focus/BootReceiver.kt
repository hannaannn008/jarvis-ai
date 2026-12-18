package com.nexora.jarvis.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

/**
 * Restores only a guardian session the device owner explicitly enabled before reboot.
 * Android force-stop and user recovery controls remain respected.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ENABLED, false)) return

        if (!UsageMonitor(context).hasUsageAccess()) {
            prefs.edit().putBoolean(KEY_ENABLED, false).apply()
            return
        }

        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, FocusGuardianService::class.java)
            )
        } catch (_: Exception) {
            // Android may defer background starts under system policy; the user can start JARVIS manually.
        }
    }

    companion object {
        const val PREFS_NAME = "jarvis_guardian"
        const val KEY_ENABLED = "guardian_enabled"
    }
}
