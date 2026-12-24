package io.github.javadjam01.youthclock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            UpdateScheduler.ACTION_MIDNIGHT_REFRESH,
            -> {
                YouthWidgetProvider.updateAll(context)
                UpdateScheduler.sync(context)
            }
        }
    }
}
