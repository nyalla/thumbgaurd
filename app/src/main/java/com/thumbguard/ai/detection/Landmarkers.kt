package com.thumbguard.ai.detection

import android.content.Context
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker

private fun base(model: String) = BaseOptions.builder().setModelAssetPath(model).build()

class FaceLandmarkerHelper(context: Context) : AutoCloseable {
    private val task = FaceLandmarker.createFromOptions(context,
        FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(base("face_landmarker.task"))
            .setRunningMode(RunningMode.VIDEO).setNumFaces(1).build())

    fun detect(image: MPImage, timeMs: Long) =
        task.detectForVideo(image, timeMs).faceLandmarks().firstOrNull()

    override fun close() = task.close()
}

class HandLandmarkerHelper(context: Context) : AutoCloseable {
    private val task = HandLandmarker.createFromOptions(context,
        HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(base("hand_landmarker.task"))
            .setRunningMode(RunningMode.VIDEO).setNumHands(2).build())

    fun detect(image: MPImage, timeMs: Long) = task.detectForVideo(image, timeMs).landmarks()

    override fun close() = task.close()
}
