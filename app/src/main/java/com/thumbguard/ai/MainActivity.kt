package com.thumbguard.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.thumbguard.ai.camera.CameraManager
import com.thumbguard.ai.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var ui: ActivityMainBinding
    private lateinit var camera: CameraManager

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
        ui.status.text = "Camera on (detection arrives in Phase 2)"
        camera.start { message ->
            stopMonitoring()
            ui.status.text = "Camera failed: $message"
        }
    }

    private fun stopMonitoring() {
        camera.stop()
        setRunning(false)
        ui.status.text = "Monitoring is off"
    }

    private fun setRunning(running: Boolean) {
        ui.start.isEnabled = !running
        ui.stop.isEnabled = running
        ui.root.keepScreenOn = running
    }
}
