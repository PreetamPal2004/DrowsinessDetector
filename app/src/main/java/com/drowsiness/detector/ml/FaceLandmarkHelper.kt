package com.drowsiness.detector.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * MediaPipe Face Landmark helper.
 *
 * Detects 478 face landmarks and computes:
 * - Eye Aspect Ratio (EAR) for drowsiness detection
 * - Mouth Aspect Ratio (MAR) for yawn detection
 * - Eye and mouth crop regions for CNN inference
 *
 * Uses the same landmark indices as the Python reference code.
 */
class FaceLandmarkHelper(context: Context) {

    private val faceLandmarker: FaceLandmarker

    // Same landmark indices as Python code (drowsiness_cnn_3.py)
    companion object {
        // Eye landmarks
        val LEFT_EYE_IDS = intArrayOf(33, 133, 159, 145)
        val RIGHT_EYE_IDS = intArrayOf(362, 263, 386, 374)
        val ALL_EYE_IDS = LEFT_EYE_IDS + RIGHT_EYE_IDS

        // Mouth landmarks
        val MOUTH_IDS = intArrayOf(61, 291, 13, 14)

        // Padding for crop regions
        private const val EYE_PAD = 10
        private const val MOUTH_PAD = 15
    }

    init {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("face_landmarker.task")
            .build()

        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.IMAGE)
            .setNumFaces(1)
            .setMinFaceDetectionConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .build()

        faceLandmarker = FaceLandmarker.createFromOptions(context, options)
    }

    /**
     * Result containing all detection data from a single frame.
     */
    data class FaceResult(
        val faceDetected: Boolean,
        val faceBoundingBox: Rect? = null,
        val eyeCrop: Bitmap? = null,
        val mouthCrop: Bitmap? = null,
        val ear: Float = 0f,       // Eye Aspect Ratio
        val mar: Float = 0f,       // Mouth Aspect Ratio
        val earScore: Float = 0f,  // Normalized EAR → drowsiness score
        val marScore: Float = 0f   // Normalized MAR → yawn score
    )

    /**
     * Process a camera frame and return face detection results.
     */
    fun detectFace(bitmap: Bitmap): FaceResult {
        val mpImage = BitmapImageBuilder(bitmap).build()
        val result: FaceLandmarkerResult

        try {
            result = faceLandmarker.detect(mpImage)
        } catch (e: Exception) {
            return FaceResult(faceDetected = false)
        }

        if (result.faceLandmarks().isEmpty()) {
            return FaceResult(faceDetected = false)
        }

        val landmarks = result.faceLandmarks()[0]
        val w = bitmap.width
        val h = bitmap.height

        // Select the best face (centered, largest area) - same as Python logic
        val xs = landmarks.map { (it.x() * w).toInt() }
        val ys = landmarks.map { (it.y() * h).toInt() }

        val xMin = xs.min()
        val xMax = xs.max()
        val yMin = ys.min()
        val yMax = ys.max()

        val centerX = (xMin + xMax) / 2f

        // Only process faces in the center 40% of frame (driver position)
        if (centerX < 0.3f * w || centerX > 0.7f * w) {
            return FaceResult(faceDetected = false)
        }

        val faceBox = Rect(xMin, yMin, xMax, yMax)

        // Get eye crop
        val eyeCrop = getCrop(bitmap, landmarks, ALL_EYE_IDS, w, h, EYE_PAD)

        // Get mouth crop
        val mouthCrop = getCrop(bitmap, landmarks, MOUTH_IDS, w, h, MOUTH_PAD)

        // Compute EAR (same formula as Python compute_EAR)
        val ear = computeEAR(landmarks, w, h)

        // Compute MAR (same formula as Python compute_MAR)
        val mar = computeMAR(landmarks, w, h)

        // Normalize scores (same as Python)
        val earScore = 1f - normalize(ear, 0.2f, 0.35f)  // Low EAR = drowsy
        val marScore = normalize(mar, 0.2f, 0.7f)          // High MAR = yawning

        return FaceResult(
            faceDetected = true,
            faceBoundingBox = faceBox,
            eyeCrop = eyeCrop,
            mouthCrop = mouthCrop,
            ear = ear,
            mar = mar,
            earScore = earScore,
            marScore = marScore
        )
    }

    /**
     * Compute Eye Aspect Ratio using the same landmarks as Python code.
     * EAR = vertical_dist / horizontal_dist
     */
    private fun computeEAR(
        landmarks: List<com.google.mediapipe.tasks.components.containers.NormalizedLandmark>,
        w: Int, h: Int
    ): Float {
        val left = Pair(landmarks[33].x() * w, landmarks[33].y() * h)
        val right = Pair(landmarks[133].x() * w, landmarks[133].y() * h)
        val top = Pair(landmarks[159].x() * w, landmarks[159].y() * h)
        val bottom = Pair(landmarks[145].x() * w, landmarks[145].y() * h)

        val hor = dist(left, right)
        val ver = dist(top, bottom)

        return if (hor != 0f) ver / hor else 0f
    }

    /**
     * Compute Mouth Aspect Ratio using the same landmarks as Python code.
     * MAR = vertical_dist / horizontal_dist
     */
    private fun computeMAR(
        landmarks: List<com.google.mediapipe.tasks.components.containers.NormalizedLandmark>,
        w: Int, h: Int
    ): Float {
        val left = Pair(landmarks[61].x() * w, landmarks[61].y() * h)
        val right = Pair(landmarks[291].x() * w, landmarks[291].y() * h)
        val top = Pair(landmarks[13].x() * w, landmarks[13].y() * h)
        val bottom = Pair(landmarks[14].x() * w, landmarks[14].y() * h)

        val hor = dist(left, right)
        val ver = dist(top, bottom)

        return if (hor != 0f) ver / hor else 0f
    }

    /**
     * Crop a region from the bitmap based on landmark indices (with padding).
     */
    private fun getCrop(
        bitmap: Bitmap,
        landmarks: List<com.google.mediapipe.tasks.components.containers.NormalizedLandmark>,
        indices: IntArray,
        w: Int, h: Int,
        pad: Int
    ): Bitmap? {
        val xs = indices.map { (landmarks[it].x() * w).toInt() }
        val ys = indices.map { (landmarks[it].y() * h).toInt() }

        val xMin = max(0, xs.min() - pad)
        val yMin = max(0, ys.min() - pad)
        val xMax = min(w, xs.max() + pad)
        val yMax = min(h, ys.max() + pad)

        val cropW = xMax - xMin
        val cropH = yMax - yMin

        return if (cropW > 0 && cropH > 0) {
            Bitmap.createBitmap(bitmap, xMin, yMin, cropW, cropH)
        } else null
    }

    private fun dist(p1: Pair<Float, Float>, p2: Pair<Float, Float>): Float {
        return hypot(p1.first - p2.first, p1.second - p2.second)
    }

    /** Same normalization as Python: clamp(value - vmin) / (vmax - vmin) to [0, 1] */
    private fun normalize(value: Float, vMin: Float, vMax: Float): Float {
        return max(0f, min(1f, (value - vMin) / (vMax - vMin)))
    }

    fun close() {
        faceLandmarker.close()
    }
}
