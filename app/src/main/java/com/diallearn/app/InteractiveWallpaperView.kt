package com.diallearn.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hardware-accelerated full-screen interactive wallpaper for kids!
 * Renders a crisp custom WebP illustrated background (or parent's gallery photo)
 * with live animated particles, bubbles, stars, butterflies, and tap-burst magic!
 */
class InteractiveWallpaperView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private data class AmbientItem(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var radius: Float,
        var phase: Float,
        var color: Int
    )

    private data class TapBurst(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var size: Float,
        var life: Float,
        var color: Int,
        var isRing: Boolean = false
    )

    private var theme: WallpaperTheme = WallpaperTheme.SPACE
    private var bgBitmap: Bitmap? = null
    private var customPath: String = ""
    private val ambientItems = mutableListOf<AmbientItem>()
    private val bursts = mutableListOf<TapBurst>()
    private val rng = Random.Default

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val bgRect = RectF()
    private val starPath = Path()
    private var timeSec = 0f
    private var isAnimating = false

    var onMagicTap: (() -> Unit)? = null

    private val frameTick = object : Runnable {
        override fun run() {
            if (!isAnimating) return
            stepSimulation()
            invalidate()
            postDelayed(this, 24L) // smooth ~42fps, ultra battery-friendly
        }
    }

    fun configure(selectedTheme: WallpaperTheme, customGalleryPath: String = "") {
        theme = selectedTheme
        customPath = customGalleryPath
        loadBackgroundBitmap()
        if (width > 0 && height > 0) {
            seedAmbientItems(width.toFloat(), height.toFloat())
        }
        invalidate()
    }

    private fun loadBackgroundBitmap() {
        bgBitmap?.recycle()
        bgBitmap = null

        if (customPath.isNotBlank() && File(customPath).exists()) {
            try {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                bgBitmap = BitmapFactory.decodeFile(customPath, opts)
            } catch (_: Exception) {
            }
        }
        if (bgBitmap == null) {
            val resId = when (theme) {
                WallpaperTheme.SPACE -> R.drawable.wp_space
                WallpaperTheme.MEADOW -> R.drawable.wp_meadow
                WallpaperTheme.OCEAN -> R.drawable.wp_ocean
                WallpaperTheme.SAFARI -> R.drawable.wp_safari
            }
            try {
                bgBitmap = BitmapFactory.decodeResource(resources, resId)
            } catch (_: Exception) {
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bgRect.set(0f, 0f, w.toFloat(), h.toFloat())
        seedAmbientItems(w.toFloat(), h.toFloat())
    }

    private fun seedAmbientItems(w: Float, h: Float) {
        ambientItems.clear()
        val count = 20
        val palette = when (theme) {
            WallpaperTheme.SPACE -> listOf(Color.WHITE, Color.parseColor("#FEF08A"), Color.parseColor("#BAE6FD"))
            WallpaperTheme.MEADOW -> listOf(Color.WHITE, Color.parseColor("#FDE047"), Color.parseColor("#F9A8D4"))
            WallpaperTheme.OCEAN -> listOf(Color.parseColor("#E0F2FE"), Color.parseColor("#BAE6FD"), Color.parseColor("#A5F3FC"))
            WallpaperTheme.SAFARI -> listOf(Color.parseColor("#FEF08A"), Color.parseColor("#FDBA74"), Color.parseColor("#FDE047"))
        }
        for (i in 0 until count) {
            val vx = when (theme) {
                WallpaperTheme.MEADOW -> rng.nextFloat() * 0.9f + 0.3f
                WallpaperTheme.OCEAN -> (rng.nextFloat() - 0.5f) * 0.4f
                else -> (rng.nextFloat() - 0.5f) * 0.5f
            }
            val vy = when (theme) {
                WallpaperTheme.OCEAN -> -(rng.nextFloat() * 1.4f + 0.6f)
                WallpaperTheme.SAFARI -> -(rng.nextFloat() * 0.5f + 0.15f)
                else -> (rng.nextFloat() - 0.5f) * 0.3f
            }
            ambientItems.add(
                AmbientItem(
                    x = rng.nextFloat() * w,
                    y = rng.nextFloat() * h,
                    vx = vx,
                    vy = vy,
                    radius = rng.nextFloat() * 12f + 6f,
                    phase = rng.nextFloat() * 6.28f,
                    color = palette.random(rng)
                )
            )
        }
    }

    fun spawnCelebrationBurst() {
        if (width <= 0 || height <= 0) return
        spawnTapMagic(width * 0.5f, height * 0.38f, 22)
    }

    fun spawnTapMagic(cx: Float, cy: Float, count: Int = 10) {
        val colors = listOf(
            Color.parseColor("#FDE047"),
            Color.parseColor("#38BDF8"),
            Color.parseColor("#F472B6"),
            Color.parseColor("#4ADE80"),
            Color.WHITE
        )
        // Expanding water/glow ripple ring
        bursts.add(TapBurst(cx, cy, 0f, 0f, 18f, 1f, Color.WHITE, isRing = true))

        for (i in 0 until count) {
            val angle = (2.0 * PI * i / count) + rng.nextDouble(-0.2, 0.2)
            val speed = rng.nextFloat() * 6f + 2.5f
            bursts.add(
                TapBurst(
                    x = cx,
                    y = cy,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat(),
                    size = rng.nextFloat() * 10f + 7f,
                    life = 1.0f,
                    color = colors.random(rng),
                    isRing = false
                )
            )
        }
        invalidate()
    }

    private fun stepSimulation() {
        timeSec += 0.04f
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)

        for (item in ambientItems) {
            item.x += item.vx
            item.y += item.vy
            if (theme == WallpaperTheme.OCEAN) {
                item.x += sin(timeSec * 2f + item.phase) * 0.5f
            }
            if (item.x < -30f) item.x = w + 25f
            if (item.x > w + 30f) item.x = -25f
            if (item.y < -30f) item.y = h + 25f
            if (item.y > h + 30f) item.y = -25f
        }

        val iter = bursts.iterator()
        while (iter.hasNext()) {
            val b = iter.next()
            if (b.isRing) {
                b.size += 5.5f
                b.life -= 0.055f
            } else {
                b.x += b.vx
                b.y += b.vy
                b.vy += 0.14f
                b.life -= 0.038f
            }
            if (b.life <= 0f) iter.remove()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = bgBitmap
        if (bmp != null && !bmp.isRecycled) {
            canvas.drawBitmap(bmp, null, bgRect, null)
        } else {
            canvas.drawColor(Color.parseColor("#1E1B4B"))
        }

        // Draw live ambient interactive elements
        for (item in ambientItems) {
            val pulse = 0.55f + 0.45f * sin(timeSec * 2.5f + item.phase)
            when (theme) {
                WallpaperTheme.OCEAN -> {
                    strokePaint.color = item.color
                    strokePaint.alpha = (165 * pulse).toInt().coerceIn(50, 220)
                    canvas.drawCircle(item.x, item.y, item.radius, strokePaint)
                    paint.color = Color.WHITE
                    paint.alpha = 150
                    canvas.drawCircle(item.x - item.radius * 0.32f, item.y - item.radius * 0.32f, item.radius * 0.22f, paint)
                }
                WallpaperTheme.SPACE -> {
                    paint.color = item.color
                    paint.alpha = (255 * pulse).toInt().coerceIn(60, 255)
                    drawStarShape(canvas, item.x, item.y, item.radius * 0.7f, paint)
                }
                WallpaperTheme.MEADOW -> {
                    paint.color = item.color
                    paint.alpha = 185
                    canvas.drawCircle(item.x, item.y, item.radius * 0.75f, paint)
                    canvas.drawCircle(item.x + item.radius * 0.5f, item.y + 2f, item.radius * 0.55f, paint)
                }
                WallpaperTheme.SAFARI -> {
                    paint.color = item.color
                    paint.alpha = (230 * pulse).toInt().coerceIn(40, 240)
                    canvas.drawCircle(item.x, item.y, item.radius * 0.48f, paint)
                }
            }
        }

        // Draw playful tap bursts
        for (b in bursts) {
            val alpha = (255 * b.life).toInt().coerceIn(0, 255)
            if (b.isRing) {
                strokePaint.color = b.color
                strokePaint.alpha = alpha
                canvas.drawCircle(b.x, b.y, b.size, strokePaint)
            } else {
                paint.color = b.color
                paint.alpha = alpha
                drawStarShape(canvas, b.x, b.y, b.size, paint)
            }
        }
    }

    private fun drawStarShape(canvas: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
        starPath.reset()
        val inner = r * 0.45f
        for (i in 0 until 8) {
            val angle = (i * PI / 4.0)
            val rad = if (i % 2 == 0) r else inner
            val px = cx + (rad * cos(angle)).toFloat()
            val py = cy + (rad * sin(angle)).toFloat()
            if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
        }
        starPath.close()
        canvas.drawPath(starPath, p)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            spawnTapMagic(event.x, event.y, 12)
            onMagicTap?.invoke()
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isAnimating = true
        post(frameTick)
    }

    override fun onDetachedFromWindow() {
        isAnimating = false
        removeCallbacks(frameTick)
        bgBitmap?.recycle()
        bgBitmap = null
        super.onDetachedFromWindow()
    }
}
