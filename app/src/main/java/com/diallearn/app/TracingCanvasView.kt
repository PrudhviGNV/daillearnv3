package com.diallearn.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/**
 * Interactive toddler finger-tracing canvas:
 * Displays a giant bold guide letter/number/shape; as the child traces with their finger,
 * it draws a bright rainbow sparkle trail and triggers [onTraceComplete] once enough path is traced!
 */
class TracingCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var symbol: String = "A"
    private var totalDistancePx = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var completed = false
    private var colorIdx = 0

    var onTraceComplete: (() -> Unit)? = null

    private val rainbowColors = listOf(
        Color.parseColor("#EF4444"),
        Color.parseColor("#F59E0B"),
        Color.parseColor("#10B981"),
        Color.parseColor("#3B82F6"),
        Color.parseColor("#8B5CF6"),
        Color.parseColor("#EC4899")
    )

    private data class ColoredStroke(val path: Path, val color: Int)
    private val strokes = mutableListOf<ColoredStroke>()
    private var activeStroke: ColoredStroke? = null

    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F59E0B")
        style = Paint.Style.STROKE
        strokeWidth = 6f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 26f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val rocketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 46f
        textAlign = Paint.Align.CENTER
    }

    fun setSymbol(newSymbol: String) {
        symbol = newSymbol
        resetTracing()
    }

    fun resetTracing() {
        strokes.clear()
        activeStroke = null
        totalDistancePx = 0f
        completed = false
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width * 0.5f
        val textSizePx = minOf(width, height) * 0.72f
        guidePaint.textSize = textSizePx
        outlinePaint.textSize = textSizePx
        val baseline = height * 0.5f - (guidePaint.descent() + guidePaint.ascent()) / 2f

        // Giant friendly letter guide
        canvas.drawText(symbol, cx, baseline, guidePaint)
        canvas.drawText(symbol, cx, baseline, outlinePaint)

        // Rainbow finger strokes
        for (s in strokes) {
            trailPaint.color = s.color
            canvas.drawPath(s.path, trailPaint)
        }

        // Little rocket riding the child's finger
        if (activeStroke != null) {
            canvas.drawText("🚀", lastX, lastY - 12f, rocketPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (completed) return true
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                val p = Path().apply { moveTo(event.x, event.y) }
                val st = ColoredStroke(p, rainbowColors[colorIdx % rainbowColors.size])
                colorIdx++
                strokes.add(st)
                activeStroke = st
                lastX = event.x
                lastY = event.y
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dist = hypot(event.x - lastX, event.y - lastY)
                if (dist > 4f) {
                    activeStroke?.path?.lineTo(event.x, event.y)
                    totalDistancePx += dist
                    lastX = event.x
                    lastY = event.y
                    invalidate()

                    val threshold = minOf(width, height).coerceAtLeast(240) * 1.35f
                    if (totalDistancePx >= threshold && !completed) {
                        completed = true
                        onTraceComplete?.invoke()
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activeStroke = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
