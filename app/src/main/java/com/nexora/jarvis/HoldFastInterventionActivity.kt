package com.nexora.jarvis

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle

/**
 * User-triggered handoff from a JARVIS notification to Hold Fast.
 * Android treats the notification tap as a user action; the activity then opens the
 * narrow Hold Fast bridge, which presents a visible confirmation prompt.
 */
class HoldFastInterventionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val message = intent.getStringExtra(EXTRA_MESSAGE)
            ?.take(500)
            ?: "Return to your study mission."

        val bridgeIntent = Intent(ACTION_MENTOR_INTERVENTION)
            .setClassName(HOLDFAST_PACKAGE, HOLDFAST_BRIDGE)
            .putExtra(EXTRA_MESSAGE, message)

        try {
            startActivityForResult(bridgeIntent, REQUEST_BRIDGE)
        } catch (_: Exception) {
            AlertDialog.Builder(this)
                .setTitle("Hold Fast is unavailable")
                .setMessage("JARVIS is still monitoring locally. Install or update Hold Fast to use the companion handoff.")
                .setPositiveButton("OK") { _, _ -> finish() }
                .setOnCancelListener { finish() }
                .show()
        }
    }

    @Deprecated("Legacy activity result is used for the cross-app companion handshake.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_BRIDGE) finish()
    }

    companion object {
        const val EXTRA_MESSAGE = "mentor_message"
        private const val HOLDFAST_PACKAGE = "com.lockin.app"
        private const val HOLDFAST_BRIDGE = "com.lockin.app.JarvisBridgeActivity"
        private const val ACTION_MENTOR_INTERVENTION = "com.nexora.jarvis.action.MENTOR_INTERVENTION"
        private const val REQUEST_BRIDGE = 7201
    }
}
