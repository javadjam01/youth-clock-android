package io.github.javadjam01.youthclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import java.time.Instant

object UpdateScheduler {
    const val ACTION_MIDNIGHT_REFRESH = "io.github.javadjam01.youthclock.ACTION_MIDNIGHT_REFRESH"
    private const val REQUEST_CODE = 1001

    /** Schedules a single daily RTC alarm when at least one widget exists; cancels otherwise. */
    fun sync(context: Context) {
        if (hasPlacedWidgets(context)) {
            scheduleNextMidnight(context)
        } else {
            cancel(context)
        }
    }

    fun hasPlacedWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, YouthWidgetProvider::class.java)
        return manager.getAppWidgetIds(component).isNotEmpty()
    }

    fun scheduleNextMidnight(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val now = Instant.now()
        val config = Prefs.load(context)
        val includeUrgency = config != null && !YouthClock.isAfterYouth(config, now)
        val triggerAt = YouthClock.nextWidgetRefreshTriggerMillis(now, includeUrgencyBoundaries = includeUrgency)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC,
            triggerAt,
            refreshPendingIntent(context),
        )
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        alarmManager.cancel(refreshPendingIntent(context))
    }

    private fun refreshPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, SystemEventReceiver::class.java).apply {
            action = ACTION_MIDNIGHT_REFRESH
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
