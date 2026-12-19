package com.nexora.jarvis.focus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import java.time.LocalDate
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.nexora.jarvis.HoldFastInterventionActivity
import com.nexora.jarvis.MainActivity
import com.nexora.jarvis.brain.ActivityKind
import com.nexora.jarvis.brain.InterventionLevel
import com.nexora.jarvis.brain.MentorBrain

/**
 * Opt-in foreground guardian. It uses Android Usage Access only to classify app transitions.
 * Hold Fast remains responsible for its own focus enforcement; JARVIS only issues mentor nudges.
 */
class FocusGuardianService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val monitor by lazy { UsageMonitor(this) }
    private val brain = MentorBrain()
    private var currentPackage: String? = null
    private var lastQueryTime = System.currentTimeMillis() - 15_000L
    private val distractionGate = SustainedDistractionGate()
    private var distractionCount = 0
    private val interventionThrottle = InterventionThrottle()
    private var interventionState = InterventionThrottle.State()

    private val poll = object : Runnable {
        override fun run() {
            if (!monitor.hasUsageAccess()) {
                setGuardianEnabled(false)
                updateGuardianNotification("Usage Access is off. Open JARVIS to reconnect.")
                stopSelf()
                return
            }

            val now = System.currentTimeMillis()
            val powerManager = getSystemService(PowerManager::class.java)
            if (powerManager?.isInteractive != true) {
                // Advance the query cursor while asleep. Otherwise wake-up can replay old
                // foreground events from the locked interval and misidentify the active app.
                lastQueryTime = now
                currentPackage = null
                resetDistractionWindow()
                updateGuardianNotification("Display is off · distraction timer paused")
                handler.postDelayed(this, POLL_INTERVAL_MS)
                return
            }

            // Wall-clock corrections must not create an oversized or reversed UsageEvents window.
            if (now <= lastQueryTime) {
                lastQueryTime = now
                currentPackage = null
                resetDistractionWindow()
                updateGuardianNotification("Device time changed · waiting for fresh app activity")
                handler.postDelayed(this, POLL_INTERVAL_MS)
                return
            }

            currentPackage = try {
                monitor.updateForegroundPackage(currentPackage, lastQueryTime, now)
            } catch (_: SecurityException) {
                currentPackage = null
                resetDistractionWindow()
                setGuardianEnabled(false)
                updateGuardianNotification("Usage Access was revoked. Re-enable it in Android Settings.")
                stopSelf()
                return
            }
            lastQueryTime = now

            val pkg = currentPackage
            if (!isHoldFastFocusFresh(now)) {
                resetDistractionWindow()
                updateGuardianNotification("Waiting for a recent ACTIVE Hold Fast focus snapshot. Sync Hold Fast in JARVIS.")
                handler.postDelayed(this, POLL_INTERVAL_MS)
                return
            }
            val kind = pkg?.takeIf {
                it != packageName && it != HOLDFAST_PACKAGE && it != SYSTEM_UI
            }?.let(monitor::classify) ?: ActivityKind.UNKNOWN

            if (distractionGate.shouldIntervene(pkg, kind, now)) {
                evaluateDistraction(kind, now)
            }

            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannels()
        interventionState = loadInterventionState()
        startForeground(NOTIFICATION_ID, guardianNotification("Starting local focus monitor…"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            setGuardianEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!monitor.hasUsageAccess()) {
            setGuardianEnabled(false)
            updateGuardianNotification("Usage Access is required. Enable it in Android Settings.")
            stopSelf()
            return START_NOT_STICKY
        }
        setGuardianEnabled(true)
        handler.removeCallbacks(poll)
        handler.post(poll)
        updateGuardianNotification("Monitoring app transitions locally · 5-second target")
        return START_STICKY
    }

    private fun setGuardianEnabled(enabled: Boolean) {
        getSharedPreferences(BootReceiver.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(BootReceiver.KEY_ENABLED, enabled)
            .apply()
    }

    private fun resetDistractionWindow() {
        distractionGate.reset()
    }

    private fun isHoldFastFocusFresh(now: Long): Boolean {
        val prefs = getSharedPreferences(HOLDFAST_STATUS_PREFS, Context.MODE_PRIVATE)
        val active = prefs.getBoolean(HOLDFAST_FOCUS_ACTIVE, false)
        val checkedAt = prefs.getLong(HOLDFAST_CHECKED_AT, 0L)
        return active && checkedAt > 0L && now >= checkedAt &&
            now - checkedAt <= HOLDFAST_STATUS_MAX_AGE_MS
    }

    private fun evaluateDistraction(kind: ActivityKind, now: Long) {
        val day = LocalDate.now().toString()
        if (!interventionThrottle.canIntervene(now, day, interventionState)) {
            updateGuardianNotification("No new nudge sent · cooldown or six-nudges-per-day cap active")
            return
        }
        distractionCount += 1
        val decision = brain.evaluate(
            activity = kind,
            confidence = .92f,
            repeatedDistractions = (distractionCount - 1).coerceAtLeast(0),
            missionLabel = "your active Hold Fast mission"
        )
        if (decision.level == InterventionLevel.NONE) return
        if (!canPostInterventionNotifications()) {
            updateGuardianNotification("Mentor nudge not delivered · enable JARVIS notifications and the Mentor Interventions channel")
            return
        }
        interventionState = interventionThrottle.record(now, day, interventionState)
        saveInterventionState(interventionState)
        updateGuardianNotification("Nudge sent · ${interventionState.interventionsToday}/6 today · 2-minute cooldown")
        showIntervention(decision.message, decision.level.name, decision.shouldRequestHoldFastAction)
    }

    private fun canPostInterventionNotifications(): Boolean {
        val manager = getSystemService(NotificationManager::class.java)
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return false
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = manager.getNotificationChannel(INTERVENTION_CHANNEL_ID) ?: return false
            if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    private fun showIntervention(message: String, level: String, offerHoldFast: Boolean) {
        val openApp = PendingIntent.getActivity(
            this,
            4109,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, INTERVENTION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("JARVIS · $level")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)

        if (offerHoldFast) {
            val handoff = PendingIntent.getActivity(
                this,
                4110,
                Intent(this, HoldFastInterventionActivity::class.java)
                    .putExtra(HoldFastInterventionActivity.EXTRA_MESSAGE, message),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_media_play, "HAND OFF TO HOLD FAST", handoff)
        }

        val overlayEnabled = getSharedPreferences(HologramOverlayService.PREFS, Context.MODE_PRIVATE)
            .getBoolean(HologramOverlayService.KEY_ENABLED, false)
        if (overlayEnabled && android.provider.Settings.canDrawOverlays(this)) {
            try {
                startService(Intent(this, HologramOverlayService::class.java)
                    .setAction(HologramOverlayService.ACTION_SHOW)
                    .putExtra(HologramOverlayService.EXTRA_MESSAGE, message))
            } catch (_: Exception) {
                // Notification remains the reliable fallback if Android blocks overlay startup.
            }
        }

        getSystemService(NotificationManager::class.java).notify(
            INTERVENTION_NOTIFICATION_ID,
            builder.build()
        )
    }

    private fun loadInterventionState(): InterventionThrottle.State {
        val prefs = getSharedPreferences(INTERVENTION_PREFS, Context.MODE_PRIVATE)
        return InterventionThrottle.State(
            lastInterventionAtMs = prefs.getLong(KEY_LAST_INTERVENTION_AT, 0L),
            localDay = prefs.getString(KEY_INTERVENTION_DAY, "").orEmpty(),
            interventionsToday = prefs.getInt(KEY_INTERVENTION_COUNT, 0).coerceIn(0, 6)
        )
    }

    private fun saveInterventionState(state: InterventionThrottle.State) {
        getSharedPreferences(INTERVENTION_PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_INTERVENTION_AT, state.lastInterventionAtMs)
            .putString(KEY_INTERVENTION_DAY, state.localDay)
            .putInt(KEY_INTERVENTION_COUNT, state.interventionsToday)
            .apply()
    }

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "JARVIS Focus Guardian", NotificationManager.IMPORTANCE_LOW)
        )
        manager.createNotificationChannel(
            NotificationChannel(INTERVENTION_CHANNEL_ID, "JARVIS Mentor Interventions", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun guardianNotification(detail: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("JARVIS is active")
            .setContentText(detail)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

    private fun updateGuardianNotification(detail: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, guardianNotification(detail))
    }

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.nexora.jarvis.action.STOP_GUARDIAN"
        private const val HOLDFAST_PACKAGE = "com.lockin.app"
        private const val SYSTEM_UI = "com.android.systemui"
        private const val HOLDFAST_STATUS_PREFS = "jarvis_holdfast_status"
        private const val HOLDFAST_FOCUS_ACTIVE = "focus_active"
        private const val HOLDFAST_CHECKED_AT = "checked_at_ms"
        private const val HOLDFAST_STATUS_MAX_AGE_MS = 90_000L
        private const val CHANNEL_ID = "jarvis_guardian"
        private const val INTERVENTION_CHANNEL_ID = "jarvis_interventions"
        private const val INTERVENTION_PREFS = "jarvis_intervention_limits"
        private const val KEY_LAST_INTERVENTION_AT = "last_intervention_at_ms"
        private const val KEY_INTERVENTION_DAY = "intervention_local_day"
        private const val KEY_INTERVENTION_COUNT = "interventions_today"
        private const val NOTIFICATION_ID = 4107
        private const val INTERVENTION_NOTIFICATION_ID = 4108
        private const val POLL_INTERVAL_MS = 5_000L

    }
}
