package io.github.javadjam01.youthclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.roundToInt

/** Palette for the battery-style percentage gauge. */
data class BatteryColors(
    val track: Int,
    val border: Int,
    val fill: Int,
    val textOnFill: Int,
    val textOnTrack: Int,
) {
    companion object {
        fun fromContext(context: Context, borderOverride: Int? = null): BatteryColors = BatteryColors(
            track = context.getColor(R.color.progress_track),
            border = borderOverride ?: context.getColor(R.color.border_subtle),
            fill = context.getColor(R.color.accent),
            textOnFill = context.getColor(R.color.accent_on),
            textOnTrack = context.getColor(R.color.text_primary),
        )
    }
}

/** Reusable drawing buffers to keep BatteryGaugeView.onDraw allocation-free. */
class BatteryDrawScratch {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = boldTypeface
        fontFeatureSettings = "tnum"
    }
    val bodyRect = RectF()
    val capRect = RectF()
    val bodyPath = Path()

    companion object {
        private val boldTypeface: Typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
}

/**
 * Draws a rounded battery-style capsule with a terminal nub and split-color
 * centered percentage text clipped cleanly at the fill boundary so digits stay
 * crisp at every percentage.
 */
object BatteryGaugeRenderer {
    private const val CAP_GAP_RATIO = 0.08f
    private const val CAP_WIDTH_RATIO = 0.11f
    private const val CAP_HEIGHT_RATIO = 0.42f
    private const val RADIUS_RATIO = 0.28f

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        percent: Double,
        label: String,
        colors: BatteryColors,
        scratch: BatteryDrawScratch = BatteryDrawScratch(),
    ) {
        if (width <= 0f || height <= 0f) return

        val clamped = percent.coerceIn(0.0, 100.0).toFloat() / 100f
        val strokeWidth = (height * 0.04f).coerceAtLeast(1f)
        val halfStroke = strokeWidth / 2f

        val capGap = height * CAP_GAP_RATIO
        val capWidth = height * CAP_WIDTH_RATIO
        val bodyRight = (width - capGap - capWidth - halfStroke).coerceAtLeast(halfStroke + 1f)
        val bodyRect = scratch.bodyRect.apply { set(halfStroke, halfStroke, bodyRight, height - halfStroke) }
        val radius = bodyRect.height() * RADIUS_RATIO

        val paint = scratch.paint
        val bodyPath = scratch.bodyPath.apply {
            rewind()
            addRoundRect(bodyRect, radius, radius, Path.Direction.CW)
        }

        // 1. Track background
        paint.style = Paint.Style.FILL
        paint.color = colors.track
        canvas.drawPath(bodyPath, paint)

        // 2. Terminal cap on the right side
        val capHeight = height * CAP_HEIGHT_RATIO
        val capTop = (height - capHeight) / 2f
        val capRect = scratch.capRect.apply {
            set(bodyRight + capGap, capTop, width - halfStroke, capTop + capHeight)
        }
        val capRadius = capRect.width() * 0.55f
        paint.color = if (clamped >= 0.995f) colors.fill else colors.track
        canvas.drawRoundRect(capRect, capRadius, capRadius, paint)

        // 3. Fill clipped inside the rounded capsule so corners stay seamless
        val fillRight = bodyRect.left + bodyRect.width() * clamped
        if (clamped > 0f) {
            canvas.save()
            canvas.clipPath(bodyPath)
            canvas.clipRect(bodyRect.left, bodyRect.top, fillRight, bodyRect.bottom)
            paint.color = colors.fill
            canvas.drawPath(bodyPath, paint)
            canvas.restore()
        }

        // 4. Subtle outer border
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokeWidth
        paint.color = colors.border
        canvas.drawPath(bodyPath, paint)

        // 5. Dual-pass split-color percentage text for perfect contrast across the fill seam
        val textPaint = scratch.textPaint
        textPaint.textSize = fitTextSize(textPaint, label, bodyRect.width() * 0.80f, bodyRect.height() * 0.50f)
        val fm = textPaint.fontMetrics
        val textX = bodyRect.centerX()
        val textY = bodyRect.centerY() - (fm.ascent + fm.descent) / 2f

        if (clamped > 0f) {
            canvas.save()
            canvas.clipRect(bodyRect.left, bodyRect.top, fillRight, bodyRect.bottom)
            textPaint.color = colors.textOnFill
            canvas.drawText(label, textX, textY, textPaint)
            canvas.restore()
        }
        if (clamped < 1f) {
            canvas.save()
            canvas.clipRect(fillRight, bodyRect.top, bodyRect.right, bodyRect.bottom)
            textPaint.color = colors.textOnTrack
            canvas.drawText(label, textX, textY, textPaint)
            canvas.restore()
        }
    }

    fun renderBitmap(
        context: Context,
        widthDp: Float,
        heightDp: Float,
        percent: Double,
        label: String,
        borderOverride: Int? = null,
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        val widthPx = (widthDp * density).toInt().coerceAtLeast(1)
        val heightPx = (heightDp * density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        draw(
            canvas = canvas,
            width = widthPx.toFloat(),
            height = heightPx.toFloat(),
            percent = percent,
            label = label,
            colors = BatteryColors.fromContext(context, borderOverride),
        )
        return bitmap
    }

    private fun fitTextSize(paint: Paint, text: String, maxWidth: Float, startSize: Float): Float {
        var size = startSize
        paint.textSize = size
        val measured = paint.measureText(text)
        if (measured > maxWidth && measured > 0f) {
            size *= (maxWidth / measured)
        }
        return size
    }
}

class BatteryGaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {
    private val scratch = BatteryDrawScratch()
    private var percent: Double = 0.0
    private var lastTenths: Int = -1
    private var label: String = "0.0%"
    private var borderOverride: Int? = null
    private var colors: BatteryColors = BatteryColors.fromContext(context)

    fun setState(percent: Double, label: String, borderOverride: Int? = null) {
        val clamped = percent.coerceIn(0.0, 100.0)
        val tenths = (clamped * 10.0).roundToInt()
        if (this.lastTenths == tenths && this.label == label && this.borderOverride == borderOverride) {
            return
        }
        this.percent = clamped
        this.lastTenths = tenths
        this.label = label
        if (this.borderOverride != borderOverride) {
            this.borderOverride = borderOverride
            this.colors = BatteryColors.fromContext(context, borderOverride)
        }
        contentDescription = "$label remaining"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val availH = (height - paddingTop - paddingBottom).toFloat()
        canvas.save()
        canvas.translate(paddingLeft.toFloat(), paddingTop.toFloat())
        BatteryGaugeRenderer.draw(canvas, availW, availH, percent, label, colors, scratch)
        canvas.restore()
    }
}
