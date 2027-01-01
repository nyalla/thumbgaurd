package com.thumbguard.ai

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.thumbguard.ai.camera.FrameResult
import com.thumbguard.ai.detection.Point

/** Draws the mouth target ring, connecting line when near, and landmark dots matching preview mirroring. */
class OverlayView(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val density = context.resources.displayMetrics.density
    private fun dp(value: Float): Float = value * density

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        color = Color.WHITE
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        pathEffect = DashPathEffect(floatArrayOf(dp(6f), dp(4f)), 0f)
    }
    private val ringFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f)
    }

    private var result: FrameResult? = null

    fun show(r: FrameResult?) {
        result = r
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val r = result ?: return
        if (r.width <= 0 || r.height <= 0 || width <= 0 || height <= 0) return
        val scale = minOf(width.toFloat() / r.width, height.toFloat() / r.height)
        val w = r.width * scale
        val h = r.height * scale
        val offsetX = (width - w) / 2f
        val offsetY = (height - h) / 2f

        fun mapX(p: Point): Float = offsetX + (if (r.mirrored) 1f - p.x else p.x) * w
        fun mapY(p: Point): Float = offsetY + p.y * h

        val accent = when {
            r.status.active -> Color.parseColor("#E53935")
            r.status.near -> Color.parseColor("#F59E0B")
            else -> Color.parseColor("#2DD4BF")
        }

        val mouth = r.mouth
        if (mouth != null) {
            val mx = mapX(mouth)
            val my = mapY(mouth)

            r.faceWidthPx?.let { faceW ->
                val radius = (r.threshold * faceW * scale).coerceAtLeast(dp(8f))
                ringFillPaint.color = Color.argb(
                    if (r.status.active) 72 else if (r.status.near) 52 else 26,
                    Color.red(accent),
                    Color.green(accent),
                    Color.blue(accent)
                )
                ringPaint.color = accent
                canvas.drawCircle(mx, my, radius, ringFillPaint)
                canvas.drawCircle(mx, my, radius, ringPaint)
            }

            if (r.status.near || r.status.active) {
                r.closestThumb?.let { thumb ->
                    linePaint.color = accent
                    canvas.drawLine(mx, my, mapX(thumb), mapY(thumb), linePaint)
                }
            }

            dotPaint.color = accent
            canvas.drawCircle(mx, my, dp(6f), dotPaint)
            canvas.drawCircle(mx, my, dp(6f), outlinePaint)
        }

        val thumbColor = when {
            r.status.active -> Color.parseColor("#EF4444")
            r.status.near -> Color.parseColor("#F59E0B")
            else -> Color.parseColor("#FACC15")
        }
        r.thumbs.forEach { thumb ->
            val tx = mapX(thumb)
            val ty = mapY(thumb)
            dotPaint.color = thumbColor
            canvas.drawCircle(tx, ty, dp(6.5f), dotPaint)
            canvas.drawCircle(tx, ty, dp(6.5f), outlinePaint)
        }
    }
}
