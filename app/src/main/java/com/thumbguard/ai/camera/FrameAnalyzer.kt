package com.thumbguard.ai.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.thumbguard.ai.detection.*

data class FrameResult(
    val width: Int, val height: Int, val mouth: Point?, val thumbs: List<Point>,
    val faceFound: Boolean, val distance: Float?, val status: Status
)

/** All methods run on the single analysis thread. */
class FrameAnalyzer(
    private val context: Context,
    private val config: DetectionConfig,
    private val onResult: (FrameResult) -> Unit,
    private val onError: (String) -> Unit
) : ImageAnalysis.Analyzer {
    private val engine = ThumbDetectionEngine(config)
    private var face: FaceLandmarkerHelper? = null
    private var hand: HandLandmarkerHelper? = null
    private var lastTime = 0L
    private var dead = false

    override fun analyze(proxy: ImageProxy) = proxy.use {
        if (dead) return@use
        try {
            val faces = face ?: FaceLandmarkerHelper(context).also { face = it }
            val hands = hand ?: HandLandmarkerHelper(context).also { hand = it }
            val raw = it.toBitmap()
            val turn = Matrix().apply { postRotate(it.imageInfo.rotationDegrees.toFloat()) }
            val bitmap = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, turn, true)
            val image = BitmapImageBuilder(bitmap).build()
            lastTime = maxOf(lastTime + 1, SystemClock.uptimeMillis())

            val f = faces.detect(image, lastTime)
            val h = hands.detect(image, lastTime)
            val sx = if (config.usePixels) bitmap.width.toFloat() else 1f
            val sy = if (config.usePixels) bitmap.height.toFloat() else 1f
            fun measure(i: Int) = f!!.let { p -> Point(p[i].x() * sx, p[i].y() * sy) }
            // thumb tip = hand landmark 4; drawn points stay normalized
            val thumbs = h.map { p -> Point(p[4].x(), p[4].y()) }
            val distance = if (f == null) null else thumbs.mapNotNull { t ->
                engine.normalizedDistance(Point(t.x * sx, t.y * sy),
                    measure(13), measure(14), measure(234), measure(454))
            }.minOrNull()
            val mouth = f?.let { p ->
                Point((p[13].x() + p[14].x()) / 2, (p[13].y() + p[14].y()) / 2)
            }
            onResult(FrameResult(bitmap.width, bitmap.height, mouth, thumbs, f != null,
                distance, engine.update(distance, lastTime)))
        } catch (e: Exception) {
            dead = true
            onError(e.message ?: "Detection failed")
        }
    }

    fun close() {
        dead = true
        face?.close()
        hand?.close()
    }
}
