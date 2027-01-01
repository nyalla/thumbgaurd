package com.thumbguard.ai.camera

import android.util.Size
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.thumbguard.ai.detection.DetectionConfig
import java.util.concurrent.Executors

class CameraManager(private val activity: ComponentActivity, private val view: PreviewView) {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = ContextCompat.getMainExecutor(activity)
    private var provider: ProcessCameraProvider? = null
    private var analyzer: FrameAnalyzer? = null
    private var session = 0

    fun start(
        config: DetectionConfig,
        useFrontCamera: Boolean,
        onResult: (FrameResult) -> Unit,
        onError: (String) -> Unit
    ) {
        val mine = ++session // results from stopped sessions are ignored
        val future = ProcessCameraProvider.getInstance(activity)
        future.addListener({
            if (mine != session) return@addListener
            try {
                val cameras = future.get().also { provider = it }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                if (!cameras.hasCamera(selector)) {
                    val name = if (useFrontCamera) "Front" else "Rear"
                    onError("$name camera is not available on this device.")
                    return@addListener
                }
                val size = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()
                val preview = Preview.Builder().setResolutionSelector(size).build()
                preview.surfaceProvider = view.surfaceProvider
                val small = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(small)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                val previous = analyzer
                val next = FrameAnalyzer(
                    activity.applicationContext,
                    config,
                    useFrontCamera,
                    { r -> main.execute { if (mine == session) onResult(r) } },
                    { m -> main.execute { if (mine == session) onError(m) } }
                )
                analyzer = next
                analysis.setAnalyzer(worker, next)
                cameras.unbindAll()
                previous?.let { old -> worker.execute { old.close() } }
                cameras.bindToLifecycle(activity, selector, preview, analysis)
            } catch (e: Exception) {
                onError(e.message ?: "Unknown camera error")
            }
        }, main)
    }

    fun setThreshold(threshold: Float) {
        analyzer?.setThreshold(threshold)
    }

    fun stop() {
        session++
        provider?.unbindAll()
        analyzer?.let { old -> worker.execute { old.close() } }
        analyzer = null
    }

    fun shutdown() {
        stop()
        worker.shutdown()
    }
}
