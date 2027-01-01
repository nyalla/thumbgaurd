package com.thumbguard.ai

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import com.thumbguard.ai.alert.AlertManager
import com.thumbguard.ai.camera.CameraManager
import com.thumbguard.ai.camera.FrameResult
import com.thumbguard.ai.databinding.ActivityMainBinding
import com.thumbguard.ai.detection.DetectionConfig
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var ui: ActivityMainBinding
    private lateinit var camera: CameraManager
    private lateinit var alerts: AlertManager

    private val prefs by lazy { getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }
    private var selectedThreshold = THRESHOLD_BALANCED
    private var useFrontCamera = true
    private var isMonitoring = false
    private var events = 0

    private val permission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startMonitoring()
            else ui.status.text = getString(R.string.message_permission_denied)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = ActivityMainBinding.inflate(layoutInflater)
        setContentView(ui.root)

        camera = CameraManager(this, ui.preview)
        alerts = AlertManager(applicationContext)

        restorePreferences()
        setupControls()
    }

    private fun restorePreferences() {
        val soundOn = prefs.getBoolean(KEY_SOUND, true)
        val vibrateOn = prefs.getBoolean(KEY_VIBRATE, true)
        val sensitivity = prefs.getInt(KEY_SENSITIVITY, SENS_BALANCED)
        useFrontCamera = prefs.getBoolean(KEY_USE_FRONT, true)

        selectedThreshold = thresholdFor(sensitivity)
        alerts.soundEnabled = soundOn
        alerts.vibrationEnabled = vibrateOn

        ui.soundChip.isChecked = soundOn
        ui.vibrateChip.isChecked = vibrateOn
        ui.sensitivityGroup.check(
            when (sensitivity) {
                SENS_TIGHT -> R.id.sensTight
                SENS_EARLY -> R.id.sensEarly
                else -> R.id.sensBalanced
            }
        )
        ui.thresholdValue.text = formatRatio(selectedThreshold)
        updateCameraToggleUi()
    }

    private fun setupControls() {
        ui.switchCamera.setOnClickListener {
            useFrontCamera = !useFrontCamera
            prefs.edit().putBoolean(KEY_USE_FRONT, useFrontCamera).apply()
            updateCameraToggleUi()
            if (isMonitoring) bindCamera(resetEvents = false)
        }
        ui.soundChip.setOnCheckedChangeListener { _, checked ->
            alerts.soundEnabled = checked
            prefs.edit().putBoolean(KEY_SOUND, checked).apply()
        }
        ui.vibrateChip.setOnCheckedChangeListener { _, checked ->
            alerts.vibrationEnabled = checked
            prefs.edit().putBoolean(KEY_VIBRATE, checked).apply()
        }
        ui.sensitivityGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val sensitivity = when (checkedId) {
                R.id.sensTight -> SENS_TIGHT
                R.id.sensEarly -> SENS_EARLY
                else -> SENS_BALANCED
            }
            selectedThreshold = thresholdFor(sensitivity)
            ui.thresholdValue.text = formatRatio(selectedThreshold)
            camera.setThreshold(selectedThreshold)
            prefs.edit().putInt(KEY_SENSITIVITY, sensitivity).apply()
        }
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
        bindCamera(resetEvents = true)
    }

    private fun bindCamera(resetEvents: Boolean) {
        alerts.stopAlert()
        setRunning(true)
        if (resetEvents) {
            events = 0
            ui.eventsValue.text = "0"
        }
        ui.overlay.show(null)
        ui.distanceValue.text = "—"
        ui.dwellProgress.progress = 0
        ui.dwellProgress.setIndicatorColor(ContextCompat.getColor(this, R.color.brand_primary))
        ui.alertBanner.visibility = View.GONE
        ui.status.text = getString(R.string.message_starting)
        applyBadge(
            R.string.status_starting,
            R.color.status_watching_bg,
            R.color.status_watching_text,
            R.color.preview_stroke_watching
        )
        camera.start(
            DetectionConfig(threshold = selectedThreshold),
            useFrontCamera,
            ::showResult
        ) { message ->
            stopMonitoring()
            ui.status.text = "Monitoring failed: $message"
        }
    }

    private fun updateCameraToggleUi() {
        ui.switchCameraLabel.setText(if (useFrontCamera) R.string.camera_front else R.string.camera_rear)
        ui.switchCamera.contentDescription = getString(
            if (useFrontCamera) R.string.switch_to_rear else R.string.switch_to_front
        )
    }

    private fun showResult(r: FrameResult) {
        ui.overlay.show(r)
        if (r.status.newEvent) events++

        if (r.status.active) alerts.startAlert() else alerts.stopAlert()

        ui.distanceValue.text = r.distance?.let(::formatRatio) ?: "—"
        ui.thresholdValue.text = formatRatio(r.threshold)
        ui.eventsValue.text = events.toString()
        ui.dwellProgress.progress = (r.status.progress * 100f).toInt()
        ui.alertBanner.visibility = if (r.status.active) View.VISIBLE else View.GONE

        val indicatorColor = when {
            r.status.active -> R.color.alert_red
            r.status.near -> R.color.alert_amber
            else -> R.color.brand_primary
        }
        ui.dwellProgress.setIndicatorColor(ContextCompat.getColor(this, indicatorColor))

        when {
            r.status.active -> {
                ui.status.text = getString(R.string.message_alert)
                applyBadge(
                    R.string.status_alert,
                    R.color.status_alert_bg,
                    R.color.status_alert_text,
                    R.color.preview_stroke_alert
                )
            }
            !r.faceFound -> {
                ui.status.text = getString(R.string.message_no_face)
                applyBadge(
                    R.string.status_watching,
                    R.color.status_idle_bg,
                    R.color.status_idle_text,
                    R.color.preview_stroke_idle
                )
            }
            r.thumbs.isEmpty() -> {
                ui.status.text = getString(R.string.message_no_hand)
                applyBadge(
                    R.string.status_watching,
                    R.color.status_watching_bg,
                    R.color.status_watching_text,
                    R.color.preview_stroke_watching
                )
            }
            r.status.near -> {
                ui.status.text = String.format(
                    Locale.US,
                    "Thumb near mouth: %.1f s",
                    r.status.heldMs / 1000f
                )
                applyBadge(
                    R.string.status_near,
                    R.color.status_near_bg,
                    R.color.status_near_text,
                    R.color.preview_stroke_near
                )
            }
            else -> {
                ui.status.text = getString(R.string.message_watching)
                applyBadge(
                    R.string.status_watching,
                    R.color.status_watching_bg,
                    R.color.status_watching_text,
                    R.color.preview_stroke_watching
                )
            }
        }
    }

    private fun stopMonitoring() {
        alerts.stopAlert()
        camera.stop()
        ui.overlay.show(null)
        ui.dwellProgress.progress = 0
        ui.dwellProgress.setIndicatorColor(ContextCompat.getColor(this, R.color.brand_primary))
        ui.distanceValue.text = "—"
        ui.alertBanner.visibility = View.GONE
        setRunning(false)
        ui.status.text = getString(R.string.message_off)
        applyBadge(
            R.string.status_off,
            R.color.status_idle_bg,
            R.color.status_idle_text,
            R.color.preview_stroke_idle
        )
    }

    private fun applyBadge(labelRes: Int, bgRes: Int, textRes: Int, strokeRes: Int) {
        ui.statusPill.setText(labelRes)
        ui.statusPill.setTextColor(ContextCompat.getColor(this, textRes))
        ViewCompat.setBackgroundTintList(
            ui.statusPill,
            ColorStateList.valueOf(ContextCompat.getColor(this, bgRes))
        )
        ui.previewCard.setStrokeColor(ContextCompat.getColor(this, strokeRes))
    }

    override fun onDestroy() {
        alerts.release()
        camera.shutdown()
        super.onDestroy()
    }

    private fun setRunning(running: Boolean) {
        isMonitoring = running
        ui.start.isEnabled = !running
        ui.stop.isEnabled = running
        ui.root.keepScreenOn = running
    }

    private fun thresholdFor(sensitivity: Int): Float = when (sensitivity) {
        SENS_TIGHT -> THRESHOLD_TIGHT
        SENS_EARLY -> THRESHOLD_EARLY
        else -> THRESHOLD_BALANCED
    }

    private fun formatRatio(value: Float): String = String.format(Locale.US, "%.2f", value)

    companion object {
        private const val PREFS_NAME = "thumbguard_prefs"
        private const val KEY_SOUND = "sound_enabled"
        private const val KEY_VIBRATE = "vibration_enabled"
        private const val KEY_SENSITIVITY = "sensitivity"
        private const val KEY_USE_FRONT = "use_front_camera"

        private const val SENS_TIGHT = 0
        private const val SENS_BALANCED = 1
        private const val SENS_EARLY = 2

        private const val THRESHOLD_TIGHT = 0.10f
        private const val THRESHOLD_BALANCED = 0.16f
        private const val THRESHOLD_EARLY = 0.22f
    }
}
