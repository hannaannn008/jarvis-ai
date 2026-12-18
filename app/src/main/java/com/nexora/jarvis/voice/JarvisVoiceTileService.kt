package com.nexora.jarvis.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat

/** User-added Quick Settings control for starting/stopping a visible JARVIS voice session. */
class JarvisVoiceTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val notifications = android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        if (!granted || !notifications) {
            val open = Intent(this, com.nexora.jarvis.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivityAndCollapse(open)
            return
        }

        val prefs = getSharedPreferences(VoiceSessionService.PREFS, MODE_PRIVATE)
        val active = prefs.getBoolean(VoiceSessionService.KEY_ACTIVE, false)
        val action = if (active) VoiceSessionService.ACTION_STOP else VoiceSessionService.ACTION_START
        val service = Intent(this, VoiceSessionService::class.java).setAction(action)
        if (active) startService(service) else ContextCompat.startForegroundService(this, service)
        qsTile?.state = if (active) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        qsTile?.label = if (active) "JARVIS Voice" else "JARVIS Listening"
        qsTile?.updateTile()
    }

    private fun refreshTile() {
        val active = getSharedPreferences(VoiceSessionService.PREFS, MODE_PRIVATE)
            .getBoolean(VoiceSessionService.KEY_ACTIVE, false)
        qsTile?.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        qsTile?.label = if (active) "JARVIS Listening" else "JARVIS Voice"
        qsTile?.updateTile()
    }
}
