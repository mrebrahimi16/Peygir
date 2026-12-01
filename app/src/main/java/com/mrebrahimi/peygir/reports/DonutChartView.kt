package com.mrebrahimi.peygir.reports

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

class DonutChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var slices: List<TagSlice> = emptyList()
    private var centerTitle: String = ""
    var onSliceSelected: ((TagSlice) -> Unit)? = null

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }

    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x3364748B
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF64748B.toInt()
        textAlign = Paint.Align.CENTER
    }

    private val rect = RectF()
    private val sweepRanges = mutableListOf<Triple<Float, Float, TagSlice>>()

    fun setData(newSlices: List<TagSlice>, centerLabel: String) {
        slices = newSlices
        centerTitle = centerLabel
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width, height).toFloat()
        if (size <= 0f) return

        val stroke = size * 0.18f
        arcPaint.strokeWidth = stroke
        emptyPaint.strokeWidth = stroke

        val radius = (size - stroke) / 2f - 8f
        val cx = width / 2f
        val cy = height / 2f
        rect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        sweepRanges.clear()
        if (slices.isEmpty()) {
            canvas.drawOval(rect, emptyPaint)
        } else {
            var startAngle = -90f
            val total = slices.sumOf { it.totalRial }.coerceAtLeast(1L).toFloat()
            for (slice in slices) {
                val sweep = (slice.totalRial.toFloat() / total) * 360f
                arcPaint.color = slice.color
                canvas.drawArc(rect, startAngle, sweep, false, arcPaint)
                sweepRanges.add(Triple(startAngle, startAngle + sweep, slice))
                startAngle += sweep
            }
        }

        textPaint.textSize = size * 0.085f
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(centerTitle, cx, textY, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP && sweepRanges.isNotEmpty()) {
            val cx = width / 2f
            val cy = height / 2f
            val dx = event.x - cx
            val dy = event.y - cy
            val dist = hypot(dx, dy)
            val size = min(width, height).toFloat()
            val innerR = size * 0.20f
            val outerR = size * 0.52f
            if (dist in innerR..outerR) {
                var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                if (angle < -90f) angle += 360f
                val hit = sweepRanges.firstOrNull { (start, end, _) -> angle >= start && angle < end }
                if (hit != null) {
                    onSliceSelected?.invoke(hit.third)
                    return true
                }
            }
        }
        return true
    }
}