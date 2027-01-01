package com.thumbguard.ai.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.thumbguard.ai.detection.DetectionConfig
import com.thumbguard.ai.detection.FaceLandmarkerHelper
import com.thumbguard.ai.detection.HandLandmarkerHelper
import com.thumbguard.ai.detection.Point
import com.thumbguard.ai.detection.Status
import com.thumbguard.ai.detection.ThumbDetectionEngine

data class FrameResult(
    val width: Int,
    val height: Int,
    val mirrored: Boolean,
    val mouth: Point?,
    val thumbs: List<Point>,
    val closestThumb: Point?,
    val faceWidthPx: Float?,
    val threshold: Float,
    val faceFound: Boolean,
    val distance: Float?,
    val status: Status
)

/** Analysis runs on the single analysis thread; [setThreshold] may be called from the UI thread. */
class FrameAnalyzer(
    private val context: Context,
    config: DetectionConfig,
    private val mirrored: Boolean,
    private val onResult: (FrameResult) -> Unit,
    private val onError: (String) -> Unit
) : ImageAnalysis.Analyzer {
    private val engine = ThumbDetectionEngine(config)
    private var face: FaceLandmarkerHelper? = null
    private var hand: HandLandmarkerHelper? = null
    private var lastTime = 0L
    private var dead = false

    @Volatile
    private var pendingThreshold: Float? = null

    fun setThreshold(threshold: Float) {
        pendingThreshold = threshold
    }

    override fun analyze(proxy: ImageProxy) = proxy.use {
        if (dead) return@use
        var raw: Bitmap? = null
        var bitmap: Bitmap? = null
        try {
            pendingThreshold?.let { next ->
                engine.setThreshold(next)
                pendingThreshold = null
            }
            val currentConfig = engine.config
            val faces = face ?: FaceLandmarkerHelper(context).also { face = it }
            val hands = hand ?: HandLandmarkerHelper(context).also { hand = it }

            val converted = it.toBitmap()
            raw = converted
            val rotation = it.imageInfo.rotationDegrees
            val upright = if (rotation != 0) {
                val turn = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(converted, 0, 0, converted.width, converted.height, turn, true)
            } else {
                converted
            }
            bitmap = upright

            val frameWidth = upright.width
            val frameHeight = upright.height
            val image = BitmapImageBuilder(upright).build()
            lastTime = maxOf(lastTime + 1L, SystemClock.uptimeMillis())

            val (f, h) = try {
                faces.detect(image, lastTime) to hands.detect(image, lastTime)
            } finally {
                image.close()
            }

            val sx = if (currentConfig.usePixels) frameWidth.toFloat() else 1f
            val sy = if (currentConfig.usePixels) frameHeight.toFloat() else 1f
            fun measure(i: Int) = f!!.let { p -> Point(p[i].x() * sx, p[i].y() * sy) }

            // thumb tip = hand landmark 4; drawn points stay normalized
            val thumbs = h.map { p -> Point(p[4].x(), p[4].y()) }
            var bestDistance: Float? = null
            var closestThumb: Point? = null
            if (f != null) {
                val upper = measure(13)
                val lower = measure(14)
                val left = measure(234)
                val right = measure(454)
                for (t in thumbs) {
                    val d = engine.normalizedDistance(
                        Point(t.x * sx, t.y * sy),
                        upper,
                        lower,
                        left,
                        right
                    ) ?: continue
                    if (bestDistance == null || d < bestDistance) {
                        bestDistance = d
                        closestThumb = t
                    }
                }
            }

            val faceWidthPx = if (f != null && currentConfig.usePixels) {
                measure(234).distanceTo(measure(454))
            } else {
                null
            }
            val mouth = f?.let { p ->
                Point((p[13].x() + p[14].x()) / 2f, (p[13].y() + p[14].y()) / 2f)
            }
            onResult(
                FrameResult(
                    width = frameWidth,
                    height = frameHeight,
                    mirrored = mirrored,
                    mouth = mouth,
                    thumbs = thumbs,
                    closestThumb = closestThumb,
                    faceWidthPx = faceWidthPx,
                    threshold = currentConfig.threshold,
                    faceFound = f != null,
                    distance = bestDistance,
                    status = engine.update(bestDistance, lastTime)
                )
            )
        } catch (e: Exception) {
            dead = true
            onError(e.message ?: "Detection failed")
        } finally {
            if (raw != null && raw !== bitmap && !raw.isRecycled) {
                raw.recycle()
            }
            if (bitmap != null && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    fun close() {
        dead = true
        face?.close()
        hand?.close()
    }
}
