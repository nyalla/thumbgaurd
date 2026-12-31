package com.thumbguard.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.thumbguard.ai.camera.CameraManager
import com.thumbguard.ai.camera.FrameResult
import com.thumbguard.ai.detection.DetectionConfig
import com.thumbguard.ai.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var ui: ActivityMainBinding
    private lateinit var camera: CameraManager

    private val config = DetectionConfig()
    private var events = 0

    private val permission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startMonitoring()
            else ui.status.text = "Camera permission is needed. Allow it in the phone's app settings."
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityMainBinding.inflate(layoutInflater)
        setContentView(ui.root)
        camera = CameraManager(this, ui.preview)
        ui.start.setOnClickListener {
            val state = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            if (state == PackageManager.PERMISSION_GRANTED) startMonitoring()
            else permission.launch(Manifest.permission.CAMERA)
        }
        ui.stop.setOnClickListener { stopMonitoring() }
    }

    override fun onStop() {
        stopMonitoring() // foreground only, no automatic resume
        super.onStop()
    }

    private fun startMonitoring() {
        setRunning(true)
        events = 0
        ui.status.text = "Starting detection..."
        camera.start(config, ::showResult) { message ->
            stopMonitoring()
            ui.status.text = "Monitoring failed: $message"
        }
    }

    private fun showResult(r: FrameResult) {
        ui.overlay.show(r)
        if (r.status.newEvent) events++
        val state = when {
            r.status.active -> "Thumb at mouth detected"
            !r.faceFound -> "No face found"
            r.thumbs.isEmpty() -> "Watching (no hand)"
            r.status.near -> "Thumb near mouth: %.1f s".format(r.status.heldMs / 1000f)
            else -> "Watching"
        }
        val distance = r.distance?.let { "%.2f".format(it) } ?: "-"
        ui.status.text = "$state\nDistance: $distance   Events: $events"
    }

    private fun stopMonitoring() {
        camera.stop()
        ui.overlay.show(null)
        setRunning(false)
        ui.status.text = "Monitoring is off"
    }

    override fun onDestroy() {
        camera.shutdown()
        super.onDestroy()
    }

    private fun setRunning(running: Boolean) {
        ui.start.isEnabled = !running
        ui.stop.isEnabled = running
        ui.root.keepScreenOn = running
    }
}
