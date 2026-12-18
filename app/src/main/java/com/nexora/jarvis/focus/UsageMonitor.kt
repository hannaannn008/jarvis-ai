package com.nexora.jarvis.focus

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import com.nexora.jarvis.brain.ActivityKind

/**
 * Reads only the foreground package transitions exposed by Android Usage Access.
 * No screen contents, notifications, keystrokes, or personal messages are collected.
 */
class UsageMonitor(private val context: Context) {
    fun hasUsageAccess(): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    }

    fun updateForegroundPackage(
        previousPackage: String?,
        beginTime: Long,
        endTime: Long
    ): String? {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = manager.queryEvents(beginTime, endTime)
        val event = UsageEvents.Event()
        var current = previousPackage

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> current = event.packageName
                UsageEvents.Event.MOVE_TO_BACKGROUND -> if (current == event.packageName) current = null
                else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    when (event.eventType) {
                        UsageEvents.Event.ACTIVITY_RESUMED -> current = event.packageName
                        UsageEvents.Event.ACTIVITY_PAUSED -> if (current == event.packageName) current = null
                    }
                }
            }
        }
        return current
    }

    fun classify(packageName: String): ActivityKind = when (packageName) {
        "com.instagram.android",
        "com.facebook.katana",
        "com.snapchat.android",
        "com.reddit.frontpage",
        "com.zhiliaoapp.musically",
        "org.telegram.messenger",
        "com.twitter.android",
        "com.x.android" -> ActivityKind.SOCIAL

        "com.netflix.mediaclient",
        "com.disney.disneyplus",
        "com.amazon.avod.thirdpartyclient",
        "com.mxtech.videoplayer.ad" -> ActivityKind.ENTERTAINMENT

        // YouTube and browsers are intentionally UNKNOWN: they can contain JEE lessons.
        else -> ActivityKind.UNKNOWN
    }
}
