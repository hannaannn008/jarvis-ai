package com.nexora.jarvis.focus

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity
import android.view.ViewGroup

/** Explicit consent screen for the display-over-other-apps hologram. */
class HologramOverlaySettingsActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
        }
        status = TextView(this).apply { textSize = 16f; gravity = Gravity.CENTER }
        val permission = Button(this).apply {
            text = "OPEN ANDROID OVERLAY PERMISSION"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= 23) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
            }
        }
        val enable = Button(this).apply {
            text = "ENABLE HOLOGRAM INTERVENTIONS"
            setOnClickListener {
                if (Settings.canDrawOverlays(this@HologramOverlaySettingsActivity)) {
                    getSharedPreferences(HologramOverlayService.PREFS, MODE_PRIVATE).edit()
                        .putBoolean(HologramOverlayService.KEY_ENABLED, true).apply()
                    status.text = "Enabled. The hologram can appear during an active JARVIS focus-monitoring session."
                } else {
                    status.text = "Grant the Android overlay permission first."
                }
            }
        }
        val disable = Button(this).apply {
            text = "DISABLE HOLOGRAM INTERVENTIONS"
            setOnClickListener {
                getSharedPreferences(HologramOverlayService.PREFS, MODE_PRIVATE).edit()
                    .putBoolean(HologramOverlayService.KEY_ENABLED, false).apply()
                status.text = "Hologram interventions disabled."
                stopService(Intent(this@HologramOverlaySettingsActivity, HologramOverlayService::class.java))
            }
        }
        root.addView(TextView(this).apply {
            text = "JARVIS HOLOGRAPHIC MENTOR\n\nWhen enabled, a visible animated figure can appear over the current screen after the focus guardian detects a sustained distraction. It displays a short study reminder and automatically disappears. No camera, face recognition, or identity tracking is used."
            textSize = 17f
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        root.addView(permission, LinearLayout.LayoutParams(-1, -2))
        root.addView(enable, LinearLayout.LayoutParams(-1, -2))
        root.addView(disable, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) {
            val enabled = getSharedPreferences(HologramOverlayService.PREFS, MODE_PRIVATE)
                .getBoolean(HologramOverlayService.KEY_ENABLED, false)
            status.text = if (Settings.canDrawOverlays(this) && enabled) "Overlay permission granted · hologram enabled"
                else if (Settings.canDrawOverlays(this)) "Overlay permission granted · hologram currently disabled"
                else "Overlay permission not granted · feature remains off"
        }
    }
}
