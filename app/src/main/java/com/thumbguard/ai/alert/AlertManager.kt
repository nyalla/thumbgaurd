package com.thumbguard.ai.alert

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Plays the bundled sos.mp3 alert and/or vibrates while a thumb-at-mouth event is active. */
class AlertManager(private val context: Context) {
    private var player: MediaPlayer? = null
    private var playerFailed = false
    private var active = false
    private var soundPlaying = false
    private var vibrating = false

    var soundEnabled: Boolean = true
        set(value) {
            field = value
            if (active) syncSound()
        }

    var vibrationEnabled: Boolean = true
        set(value) {
            field = value
            if (active) syncVibration()
        }

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun startAlert() {
        active = true
        syncSound()
        syncVibration()
    }

    fun stopAlert() {
        if (!active && !soundPlaying && !vibrating) return
        active = false
        stopSound()
        stopVibration()
    }

    fun release() {
        stopAlert()
        try {
            player?.release()
        } catch (_: Exception) {
            // ignore cleanup errors
        } finally {
            player = null
            playerFailed = false
        }
    }

    private fun syncSound() {
        if (!soundEnabled) {
            stopSound()
            return
        }
        if (soundPlaying) return
        val media = ensurePlayer() ?: return
        try {
            media.seekTo(0)
            media.start()
            soundPlaying = true
        } catch (_: IllegalStateException) {
            soundPlaying = false
        }
    }

    private fun stopSound() {
        val media = player
        if (media != null && soundPlaying) {
            try {
                if (media.isPlaying) media.pause()
                media.seekTo(0)
            } catch (_: IllegalStateException) {
                // ignore stale player state
            }
        }
        soundPlaying = false
    }

    private fun syncVibration() {
        if (!vibrationEnabled) {
            stopVibration()
            return
        }
        if (vibrating) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        try {
            val pattern = longArrayOf(0L, 280L, 220L)
            vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            vibrating = true
        } catch (_: Exception) {
            vibrating = false
        }
    }

    private fun stopVibration() {
        if (!vibrating) return
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
            // ignore cancel errors
        } finally {
            vibrating = false
        }
    }

    private fun ensurePlayer(): MediaPlayer? {
        if (player != null) return player
        if (playerFailed) return null
        return try {
            val afd = context.assets.openFd("sos.mp3")
            val media = MediaPlayer()
            afd.use { descriptor ->
                media.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                media.setDataSource(
                    descriptor.fileDescriptor,
                    descriptor.startOffset,
                    descriptor.length
                )
                media.isLooping = true
                media.prepare()
            }
            player = media
            media
        } catch (_: Exception) {
            playerFailed = true
            null
        }
    }
}
