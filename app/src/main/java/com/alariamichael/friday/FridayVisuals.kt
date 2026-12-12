package com.alariamichael.friday

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal class AmbientBackgroundView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var palette = HudPalettes.all[0]

    fun setPalette(value: HudPalette) {
        palette = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(7, 9, 12))
        paint.shader = RadialGradient(
            width * 0.9f,
            height * 0.08f,
            width * 0.8f,
            intArrayOf(withAlpha(palette.primary, 50), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = RadialGradient(
            width * 0.06f,
            height * 0.75f,
            width * 0.65f,
            intArrayOf(withAlpha(palette.primary, 22), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null
    }

    private fun withAlpha(color: Int, alpha: Int) =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
}

internal class FridayOrbView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private var palette = HudPalettes.all[0]
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 8000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        contentDescription = "Animated FRIDAY voice core"
    }

    fun setPalette(value: HudPalette) {
        palette = value
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(width, height) * 0.34f

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx,
            cy,
            radius * 1.65f,
            intArrayOf(withAlpha(palette.primary, 72), withAlpha(palette.primary, 18), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius * 1.65f, paint)
        paint.shader = null

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f
        paint.color = withAlpha(palette.primary, 155)
        canvas.drawCircle(cx, cy, radius * 1.35f, paint)
        paint.color = withAlpha(palette.primary, 95)
        canvas.drawCircle(cx, cy, radius * 1.17f, paint)

        paint.strokeWidth = 2.2f
        paint.color = palette.highlight
        val orbit = RectF(cx - radius * 1.25f, cy - radius * 1.25f, cx + radius * 1.25f, cy + radius * 1.25f)
        canvas.save()
        canvas.rotate(phase * 360f, cx, cy)
        canvas.drawArc(orbit, 205f, 72f, false, paint)
        canvas.drawArc(orbit, 25f, 34f, false, paint)
        canvas.restore()

        val barCount = 48
        for (index in 0 until barCount) {
            val angle = (2.0 * PI * index / barCount) + phase * 2.0 * PI
            val wave = (sin(index * 0.72 + phase * 8.0) + 1.0) / 2.0
            val inner = radius * 1.04f
            val outer = inner + radius * (0.04f + wave.toFloat() * 0.13f)
            paint.color = withAlpha(palette.primary, (90 + wave * 150).toInt())
            paint.strokeWidth = if (index % 4 == 0) 2.2f else 1.2f
            canvas.drawLine(
                cx + cos(angle).toFloat() * inner,
                cy + sin(angle).toFloat() * inner,
                cx + cos(angle).toFloat() * outer,
                cy + sin(angle).toFloat() * outer,
                paint,
            )
        }

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx - radius * 0.22f,
            cy - radius * 0.26f,
            radius * 1.1f,
            intArrayOf(palette.highlight, palette.primary, palette.deep),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius * 0.9f, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = palette.highlight
        canvas.drawCircle(cx, cy, radius * 0.9f, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = radius * 0.9f
        canvas.drawText("F", cx, cy + radius * 0.31f, paint)
        paint.color = withAlpha(Color.WHITE, 190)
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.textSize = radius * 0.12f
        canvas.drawText("VOICE CORE", cx, cy + radius * 0.62f, paint)
    }

    private fun withAlpha(color: Int, alpha: Int) =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
}
