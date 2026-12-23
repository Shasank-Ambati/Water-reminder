package app.waterreminder

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.min

/**
 * Custom Canvas circular hydration gauge with rounded stroke caps and centered readout.
 */
class HydrationRingView(context: Context) : View(context) {

    private val dp = resources.displayMetrics.density
    private val rect = RectF()

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 14f * dp
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 14f * dp
    }
    private val primaryTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 26f * dp
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val secondaryTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 13f * dp
    }
    private val pctTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 12f * dp
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private var sweepFraction = 0f
    private var primaryText = ""
    private var secondaryText = ""
    private var pctText = ""

    fun configure(
        currentMl: Int,
        goalMl: Int,
        primary: String,
        secondary: String,
        pctLabel: String,
        trackColor: Int,
        ringColor: Int,
        primaryColor: Int,
        secondaryColor: Int,
    ) {
        sweepFraction = if (goalMl > 0) (currentMl.toFloat() / goalMl).coerceIn(0f, 1f) else 0f
        primaryText = primary
        secondaryText = secondary
        pctText = pctLabel
        trackPaint.color = trackColor
        progressPaint.color = ringColor
        primaryTextPaint.color = primaryColor
        secondaryTextPaint.color = secondaryColor
        pctTextPaint.color = ringColor
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width, height).toFloat()
        val pad = 16f * dp
        val left = (width - size) / 2f + pad
        val top = (height - size) / 2f + pad
        rect.set(left, top, left + size - 2f * pad, top + size - 2f * pad)

        canvas.drawArc(rect, 135f, 270f, false, trackPaint)
        if (sweepFraction > 0f) {
            canvas.drawArc(rect, 135f, 270f * sweepFraction, false, progressPaint)
        }

        val cx = width / 2f
        val cy = height / 2f
        canvas.drawText(pctText, cx, cy - 22f * dp, pctTextPaint)
        canvas.drawText(primaryText, cx, cy + 6f * dp, primaryTextPaint)
        canvas.drawText(secondaryText, cx, cy + 26f * dp, secondaryTextPaint)
    }
}

/**
 * Custom Canvas 7-day bar chart with a dashed goal reference line and rounded bars.
 */
class WeeklyChartView(context: Context) : View(context) {

    private val dp = resources.displayMetrics.density
    private val barRect = RectF()

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val goalLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * dp
        pathEffect = DashPathEffect(floatArrayOf(6f * dp, 4f * dp), 0f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11f * dp
    }
    private val goalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        textSize = 10f * dp
    }

    private var days: List<HydrationHistory.DayRecord> = emptyList()
    private var today: LocalDate = LocalDate.now()
    private var goalMl: Int = HydrationHistory.DEFAULT_GOAL_ML
    private var trackColor = 0
    private var accentColor = 0
    private var successColor = 0
    private var dimColor = 0

    fun configure(
        days: List<HydrationHistory.DayRecord>,
        today: LocalDate,
        goalMl: Int,
        trackColor: Int,
        accentColor: Int,
        successColor: Int,
        dimColor: Int,
    ) {
        this.days = days
        this.today = today
        this.goalMl = goalMl.coerceAtLeast(1)
        this.trackColor = trackColor
        this.accentColor = accentColor
        this.successColor = successColor
        this.dimColor = dimColor
        goalLinePaint.color = dimColor
        goalLinePaint.alpha = 110
        goalLabelPaint.color = dimColor
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (days.isEmpty()) return

        val topPad = 14f * dp
        val bottomPad = 22f * dp
        val chartH = (height - topPad - bottomPad).coerceAtLeast(1f)
        val maxVal = maxOf(goalMl, days.maxOfOrNull { it.ml } ?: goalMl).toFloat()

        // Dashed goal line
        val goalY = topPad + chartH * (1f - (goalMl / maxVal).coerceIn(0f, 1f))
        canvas.drawLine(0f, goalY, width.toFloat(), goalY, goalLinePaint)

        val colW = width.toFloat() / days.size
        val barW = min(22f * dp, colW * 0.48f)
        val radius = 6f * dp

        days.forEachIndexed { idx, rec ->
            val cx = colW * idx + colW / 2f
            val frac = (rec.ml / maxVal).coerceIn(0f, 1f)
            val barH = if (rec.ml == 0) 4f * dp else (chartH * frac).coerceAtLeast(6f * dp)
            val barTop = topPad + chartH - barH
            val barBottom = topPad + chartH

            barPaint.color = when {
                rec.ml == 0 -> trackColor
                rec.ml >= rec.goalMl -> successColor
                else -> accentColor
            }
            barRect.set(cx - barW / 2f, barTop, cx + barW / 2f, barBottom)
            canvas.drawRoundRect(barRect, radius, radius, barPaint)

            val isToday = rec.date == today
            labelPaint.color = if (isToday) accentColor else dimColor
            labelPaint.typeface = if (isToday) {
                Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            } else {
                Typeface.DEFAULT
            }
            val dayName = rec.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                .take(3)
            canvas.drawText(dayName, cx, height - 4f * dp, labelPaint)
        }
    }
}
