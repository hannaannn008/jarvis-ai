package com.nexora.jarvis.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // Restore only the user-enabled guardian state after the persistence layer is implemented.
            // Deliberately does not auto-enable monitoring in this initial scaffold.
        }
    }
}
