package io.github.javadjam01.youthclock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.Instant
import java.time.ZoneId

class YouthWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val config = Prefs.load(context)
        val useWeeks = Prefs.loadUseTotalWeeks(context)
        for (id in appWidgetIds) {
            val views = buildViewsForOptions(
                context,
                appWidgetManager.getAppWidgetOptions(id),
                config,
                useWeeks,
                now,
                zone,
            )
            appWidgetManager.updateAppWidget(id, views)
        }
        UpdateScheduler.sync(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val now = Instant.now()
        val views = buildViewsForOptions(
            context,
            newOptions,
            Prefs.load(context),
            Prefs.loadUseTotalWeeks(context),
            now,
            ZoneId.systemDefault(),
        )
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    override fun onDisabled(context: Context) {
        UpdateScheduler.cancel(context)
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, YouthWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val now = Instant.now()
            val zone = ZoneId.systemDefault()
            val config = Prefs.load(context)
            val useWeeks = Prefs.loadUseTotalWeeks(context)
            for (id in ids) {
                manager.updateAppWidget(
                    id,
                    buildViewsForOptions(
                        context,
                        manager.getAppWidgetOptions(id),
                        config,
                        useWeeks,
                        now,
                        zone,
                    ),
                )
            }
        }

        internal fun buildPreviewViews(context: Context): RemoteViews {
            val now = Instant.now()
            val zone = ZoneId.systemDefault()
            val config = Prefs.load(context)
            val useWeeks = Prefs.loadUseTotalWeeks(context)
            val spec = WidgetLayoutSizer.compute(
                WidgetLayoutSizer.DEFAULT_PREVIEW_WIDTH_DP,
                WidgetLayoutSizer.DEFAULT_PREVIEW_HEIGHT_DP,
            )
            val snap = config?.let { YouthClock.snapshot(it, now, zone) }
            val wc = config?.let { YouthClock.widgetCountdown(it, now, zone) }
            val urgency = if (snap == null || snap.phase == YouthPhase.AFTER_YOUTH) {
                DayUrgency.NORMAL
            } else {
                YouthClock.dayUrgency(now, zone)
            }
            return buildSizedViews(context, spec, config, useWeeks, snap, wc, urgency, null)
        }

        private fun buildViewsForOptions(
            context: Context,
            options: Bundle,
            config: YouthConfig?,
            useWeeks: Boolean,
            now: Instant,
            zone: ZoneId,
        ): RemoteViews {
            val snap = config?.let { YouthClock.snapshot(it, now, zone) }
            val wc = if (config != null && snap?.phase != YouthPhase.AFTER_YOUTH) {
                YouthClock.widgetCountdown(config, now, zone)
            } else {
                null
            }
            val urgency = if (snap == null || snap.phase == YouthPhase.AFTER_YOUTH) {
                DayUrgency.NORMAL
            } else {
                YouthClock.dayUrgency(now, zone)
            }
            // Share bitmaps across identical quantized battery dimensions (portrait/landscape).
            val bitmapCache = HashMap<Long, Bitmap>(2)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val sizes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    options.getParcelableArrayList(
                        AppWidgetManager.OPTION_APPWIDGET_SIZES,
                        SizeF::class.java,
                    )
                } else {
                    @Suppress("DEPRECATION")
                    options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                }
                if (!sizes.isNullOrEmpty()) {
                    val map = LinkedHashMap<SizeF, RemoteViews>(sizes.size)
                    for (size in sizes) {
                        val spec = WidgetLayoutSizer.compute(size.width, size.height)
                        map[size] = buildSizedViews(
                            context, spec, config, useWeeks, snap, wc, urgency, bitmapCache,
                        )
                    }
                    return RemoteViews(map)
                }
            }

            val isLandscape = context.resources.configuration.orientation ==
                Configuration.ORIENTATION_LANDSCAPE
            val widthDp = if (isLandscape) {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
            } else {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            }.let { if (it > 0) it.toFloat() else WidgetLayoutSizer.DEFAULT_PREVIEW_WIDTH_DP }

            val heightDp = if (isLandscape) {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            } else {
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            }.let { if (it > 0) it.toFloat() else WidgetLayoutSizer.DEFAULT_PREVIEW_HEIGHT_DP }

            return buildSizedViews(
                context,
                WidgetLayoutSizer.compute(widthDp, heightDp),
                config,
                useWeeks,
                snap,
                wc,
                urgency,
                bitmapCache,
            )
        }

        private fun buildSizedViews(
            context: Context,
            spec: WidgetLayoutSpec,
            config: YouthConfig?,
            useWeeks: Boolean,
            snap: YouthSnapshot?,
            wc: WidgetCountdown?,
            urgency: DayUrgency,
            bitmapCache: MutableMap<Long, Bitmap>?,
        ): RemoteViews {
            val layoutId = if (spec.stacked) R.layout.widget_youth_tall else R.layout.widget_youth
            val views = RemoteViews(context.packageName, layoutId)
            val density = context.resources.displayMetrics.density

            val padH = (spec.padHDp * density).toInt()
            val padV = (spec.padVDp * density).toInt()
            views.setViewPadding(R.id.widget_root, padH, padV, padH, padV)
            views.setTextViewTextSize(R.id.widget_value, TypedValue.COMPLEX_UNIT_DIP, spec.yearsDaysSp)
            views.setTextViewTextSize(R.id.widget_chrono, TypedValue.COMPLEX_UNIT_DIP, spec.chronoSp)

            val gapPx = (spec.innerGapDp * density).toInt()
            if (spec.stacked) {
                views.setViewPadding(R.id.widget_bottom_row, 0, gapPx, 0, 0)
            } else {
                views.setViewPadding(R.id.widget_chrono, gapPx, 0, 0, 0)
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            if (config == null || snap == null) {
                views.setTextViewText(
                    R.id.widget_value,
                    context.getString(R.string.widget_unconfigured_title),
                )
                views.setViewVisibility(R.id.widget_chrono, View.GONE)
                views.setViewVisibility(R.id.widget_battery, View.GONE)
                return views
            }

            val pctLabel = YouthClock.formatPercent(snap.percentRemaining)
            val clockColor = urgencyColor(context, urgency)
            val borderOverride = if (urgency == DayUrgency.NORMAL) null else clockColor

            val cacheKey = (spec.batteryWidthDp.toInt().toLong() shl 32) or
                (spec.batteryHeightDp.toInt().toLong() and 0xffffffffL)
            val batteryBitmap = bitmapCache?.get(cacheKey) ?: BatteryGaugeRenderer.renderBitmap(
                context = context,
                widthDp = spec.batteryWidthDp,
                heightDp = spec.batteryHeightDp,
                percent = snap.percentRemaining,
                label = pctLabel,
                borderOverride = borderOverride,
            ).also { bitmapCache?.put(cacheKey, it) }

            views.setViewVisibility(R.id.widget_battery, View.VISIBLE)
            views.setImageViewBitmap(R.id.widget_battery, batteryBitmap)
            views.setTextColor(R.id.widget_chrono, clockColor)

            when (snap.phase) {
                YouthPhase.BEFORE_YOUTH -> {
                    val countdown = wc!!
                    val datePart = YouthClock.formatDatePart(
                        countdown.years, countdown.daysOfYear, countdown.totalDays, useWeeks,
                    )
                    views.setTextViewText(R.id.widget_value, "In $datePart")
                    bindCountdownChrono(views, countdown.millisUntilMidnight)
                }

                YouthPhase.IN_YOUTH -> {
                    val countdown = wc!!
                    val datePart = YouthClock.formatDatePart(
                        countdown.years, countdown.daysOfYear, countdown.totalDays, useWeeks,
                    )
                    views.setTextViewText(R.id.widget_value, datePart)
                    bindCountdownChrono(views, countdown.millisUntilMidnight)
                }

                YouthPhase.AFTER_YOUTH -> {
                    val elapsed = YouthClock.formatDatePart(
                        snap.widgetYears,
                        snap.widgetDaysOfYear,
                        snap.totalDays,
                        useWeeks,
                    )
                    views.setTextViewText(R.id.widget_value, "Ended $elapsed ago")
                    views.setChronometer(R.id.widget_chrono, SystemClock.elapsedRealtime(), null, false)
                    views.setViewVisibility(R.id.widget_chrono, View.GONE)
                }
            }
            return views
        }

        internal fun urgencyColor(context: Context, urgency: DayUrgency): Int = when (urgency) {
            DayUrgency.NORMAL -> context.getColor(R.color.accent)
            DayUrgency.AMBER -> context.getColor(R.color.clock_amber)
            DayUrgency.CORAL -> context.getColor(R.color.clock_coral)
        }

        private fun bindCountdownChrono(views: RemoteViews, untilMidnightMs: Long) {
            val base = SystemClock.elapsedRealtime() + untilMidnightMs
            views.setViewVisibility(R.id.widget_chrono, View.VISIBLE)
            views.setChronometerCountDown(R.id.widget_chrono, true)
            views.setChronometer(R.id.widget_chrono, base, null, true)
        }
    }
}
