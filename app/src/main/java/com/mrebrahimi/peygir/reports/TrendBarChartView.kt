package com.mrebrahimi.peygir.reports

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

class TrendBarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var bars: List<MonthTrendBar> = emptyList()

    private val currentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF135B57.toInt()
        style = Paint.Style.FILL
    }

    private val lastYearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF94A3B8.toInt()
        style = Paint.Style.FILL
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF64748B.toInt()
        textAlign = Paint.Align.CENTER
    }

    fun setData(newBars: List<MonthTrendBar>) {
        bars = newBars
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (bars.isEmpty() || width <= 0 || height <= 0) return

        val padBottom = height * 0.20f
        val padTop = height * 0.08f
        val chartHeight = (height - padBottom - padTop).coerceAtLeast(1f)
        val maxVal = bars.maxOf { maxOf(it.currentRial, it.lastYearRial) }.coerceAtLeast(1L).toFloat()

        val slotW = width.toFloat() / bars.size.toFloat()
        val barW = (slotW * 0.28f).coerceAtLeast(6f)
        val gap = (slotW * 0.06f).coerceAtLeast(2f)

        labelPaint.textSize = (height * 0.11f).coerceIn(20f, 32f)

        bars.forEachIndexed { idx, item ->
            val centerX = slotW * idx + slotW / 2f
            val baseY = height - padBottom

            val hLast = (item.lastYearRial.toFloat() / maxVal) * chartHeight
            val hCurr = (item.currentRial.toFloat() / maxVal) * chartHeight

            // Last year bar (left) and current year bar (right)
            canvas.drawRoundRect(
                centerX - barW - gap / 2f,
                baseY - hLast,
                centerX - gap / 2f,
                baseY,
                6f, 6f,
                lastYearPaint
            )
            canvas.drawRoundRect(
                centerX + gap / 2f,
                baseY - hCurr,
                centerX + barW + gap / 2f,
                baseY,
                6f, 6f,
                currentPaint
            )

            canvas.drawText(item.label, centerX, height - 8f, labelPaint)
        }
    }
}