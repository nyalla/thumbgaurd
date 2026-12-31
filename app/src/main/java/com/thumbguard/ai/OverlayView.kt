package com.thumbguard.ai

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import com.thumbguard.ai.camera.FrameResult
import com.thumbguard.ai.detection.Point

/** Dots on the mouth (green) and thumb tips (yellow), mirrored like the preview. */
class OverlayView(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var result: FrameResult? = null

    fun show(r: FrameResult?) {
        result = r
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val r = result ?: return
        val scale = minOf(width.toFloat() / r.width, height.toFloat() / r.height)
        val w = r.width * scale
        val h = r.height * scale
        fun dot(p: Point, color: Int) {
            paint.color = color
            canvas.drawCircle((width - w) / 2 + (1 - p.x) * w, (height - h) / 2 + p.y * h, 14f, paint)
        }
        r.mouth?.let { dot(it, Color.GREEN) }
        r.thumbs.forEach { dot(it, Color.YELLOW) }
    }
}
