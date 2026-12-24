package io.github.javadjam01.youthclock

import kotlin.math.min

data class WidgetLayoutSpec(
    val stacked: Boolean,
    val padHDp: Float,
    val padVDp: Float,
    val chronoSp: Float,
    val yearsDaysSp: Float,
    val innerGapDp: Float,
    val batteryWidthDp: Float,
    val batteryHeightDp: Float,
)

object WidgetLayoutSizer {
    const val DEFAULT_PREVIEW_WIDTH_DP = 290f
    const val DEFAULT_PREVIEW_HEIGHT_DP = 76f
    private const val STACKED_HEIGHT_THRESHOLD_DP = 115f
    private const val BATTERY_ASPECT = 2.65f

    /**
     * Computes proportional widget typography and battery dimensions for any
     * launcher-assigned width/height (in dp), switching to a stacked 2-row
     * layout when resized tall (2+ rows) so components fill the space cleanly.
     */
    fun compute(widthDp: Float, heightDp: Float): WidgetLayoutSpec {
        val w = (if (widthDp.isFinite()) widthDp else DEFAULT_PREVIEW_WIDTH_DP).coerceAtLeast(160f)
        val h = (if (heightDp.isFinite()) heightDp else DEFAULT_PREVIEW_HEIGHT_DP).coerceAtLeast(48f)

        return if (h >= STACKED_HEIGHT_THRESHOLD_DP) {
            val padH = (w * 0.055f).coerceIn(14f, 30f)
            val padV = (h * 0.11f).coerceIn(12f, 28f)
            val innerW = (w - 2f * padH).coerceAtLeast(120f)
            val innerH = (h - 2f * padV).coerceAtLeast(70f)
            val rowGap = (innerH * 0.08f).coerceIn(6f, 16f)

            val maxChronoByW = innerW / 6.0f
            val maxChronoByH = innerH * 0.48f
            val chronoSp = min(maxChronoByW, maxChronoByH).coerceIn(20f, 64f)

            val bottomH = (innerH - chronoSp * 1.15f - rowGap).coerceAtLeast(26f)
            var batteryH = (bottomH * 0.86f).coerceIn(24f, 56f)
            var batteryW = batteryH * BATTERY_ASPECT
            val maxBatteryW = innerW * 0.52f
            if (batteryW > maxBatteryW) {
                batteryW = maxBatteryW
                batteryH = (batteryW / BATTERY_ASPECT).coerceAtLeast(20f)
            }
            val yearsDaysSp = (batteryH * 0.56f).coerceIn(13f, 28f)

            WidgetLayoutSpec(
                stacked = true,
                padHDp = padH,
                padVDp = padV,
                chronoSp = chronoSp,
                yearsDaysSp = yearsDaysSp,
                innerGapDp = rowGap,
                batteryWidthDp = batteryW,
                batteryHeightDp = batteryH,
            )
        } else {
            val padH = (w * 0.048f).coerceIn(10f, 24f)
            val padV = (h * 0.14f).coerceIn(7f, 20f)
            val innerW = (w - 2f * padH).coerceAtLeast(120f)
            val innerH = (h - 2f * padV).coerceAtLeast(30f)

            // Budget generous width for wide bold OEM fonts (e.g. "999w 6d" + "23:59:59" + battery).
            val maxByWidth = innerW / 14.0f
            val maxByHeight = innerH / 1.40f
            val chronoSp = min(maxByWidth, maxByHeight).coerceIn(12f, 40f)
            val yearsDaysSp = (chronoSp * 0.60f).coerceIn(10f, 26f)
            val innerGap = (chronoSp * 0.30f).coerceIn(4f, 14f)
            val batteryH = (chronoSp * 1.35f).coerceIn(22f, 52f)
            val batteryW = batteryH * BATTERY_ASPECT

            WidgetLayoutSpec(
                stacked = false,
                padHDp = padH,
                padVDp = padV,
                chronoSp = chronoSp,
                yearsDaysSp = yearsDaysSp,
                innerGapDp = innerGap,
                batteryWidthDp = batteryW,
                batteryHeightDp = batteryH,
            )
        }
    }
}
