package com.drowsiness.detector.detection

/**
 * Enum representing the current detection state of the driver.
 */
enum class DetectionState {
    ALERT,      // Driver is awake and normal
    DROWSY,     // Driver's eyes indicate drowsiness
    YAWNING;    // Driver is yawning

    fun isWarning(): Boolean = this != ALERT

    fun displayName(): String = when (this) {
        ALERT -> "Alert"
        DROWSY -> "Drowsy"
        YAWNING -> "Yawning"
    }

    fun emoji(): String = when (this) {
        ALERT -> "🟢"
        DROWSY -> "😴"
        YAWNING -> "🥱"
    }
}

/**
 * Data class holding all detection scores for a single frame analysis.
 */
data class DetectionScores(
    val eyeCnnScore: Float = 0f,
    val mouthCnnScore: Float = 0f,
    val earScore: Float = 0f,
    val marScore: Float = 0f,
    val fusedEyeScore: Float = 0f,
    val fusedMouthScore: Float = 0f,
    val smoothedEyeScore: Float = 0f,
    val smoothedMouthScore: Float = 0f,
    val eyeDrowsyFrames: Int = 0,
    val mouthYawnFrames: Int = 0,
    val state: DetectionState = DetectionState.ALERT,
    val faceDetected: Boolean = false
)
