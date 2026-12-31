package com.thumbguard.ai.camera

import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat

/** Owns the CameraX session. Phase 2 adds ImageAnalysis here. */
class CameraManager(private val activity: ComponentActivity, private val view: PreviewView) {
    private var provider: ProcessCameraProvider? = null
    private var wanted = false

    fun start(onError: (String) -> Unit) {
        wanted = true
        val future = ProcessCameraProvider.getInstance(activity)
        future.addListener({
            if (!wanted) return@addListener // Stop was pressed while loading
            try {
                val cameras = future.get()
                provider = cameras
                val preview = Preview.Builder().build()
                preview.surfaceProvider = view.surfaceProvider
                cameras.unbindAll()
                cameras.bindToLifecycle(activity, CameraSelector.DEFAULT_FRONT_CAMERA, preview)
            } catch (e: Exception) {
                onError(e.message ?: "Unknown camera error")
            }
        }, ContextCompat.getMainExecutor(activity))
    }

    fun stop() {
        wanted = false
        provider?.unbindAll()
    }
}
