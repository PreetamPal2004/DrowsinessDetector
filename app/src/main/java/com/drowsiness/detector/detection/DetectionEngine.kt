package com.drowsiness.detector.detection

import com.drowsiness.detector.data.PreferenceManager

/**
 * Core detection engine that fuses CNN predictions with MediaPipe features.
 *
 * This is a direct port of the Python drowsiness_cnn_3.py fusion logic:
 *
 * 1. CNN scores: eye_cnn → drowsy_prob, mouth_cnn → yawn_prob
 * 2. MediaPipe scores: EAR → drowsy_score, MAR → yawn_score
 * 3. Weighted fusion:
 *      final_eye  = W_EYE_CNN  * cnn_eye  + W_EYE_EAR  * ear_score
 *      final_mouth = W_MOUTH_CNN * cnn_mouth + W_MOUTH_MAR * mar_score
 * 4. EMA smoothing
 * 5. Frame-count thresholds with cooldown
 */
class DetectionEngine(private val prefs: PreferenceManager) {

    // ==================== FUSION WEIGHTS (from Python) ====================
    companion object {
        const val W_EYE_CNN = 0.6f
        const val W_EYE_EAR = 0.4f
        const val W_MOUTH_CNN = 0.3f
        const val W_MOUTH_MAR = 0.7f

        // EMA smoothing factors
        const val EYE_ALPHA = 0.2f
        const val MOUTH_ALPHA = 0.25f

        // Cooldown prevents re-triggering alert right after the driver recovers (10 seconds)
        const val DROWSY_COOLDOWN_MS = 10_000L
    }

    // ==================== STATE ====================
    private var eyeScoreSmooth = 0f
    private var mouthScoreSmooth = 0f

    private var eyeDrowsyFrames = 0
    private var mouthYawnFrames = 0

    // Tracks when the last alert period ended (for cooldown after recovery)
    private var lastAlertEndTime = 0L

    private var currentState = DetectionState.ALERT

    /**
     * Process one frame's worth of scores and return the updated detection result.
     *
     * @param eyeCnnScore  Drowsy probability from EyeClassifier [0,1]
     * @param mouthCnnScore Yawn probability from MouthClassifier [0,1]
     * @param earScore     Normalized EAR drowsiness score from MediaPipe [0,1]
     * @param marScore     Normalized MAR yawn score from MediaPipe [0,1]
     * @param faceDetected Whether a face was detected in this frame
     */
    fun processFrame(
        eyeCnnScore: Float,
        mouthCnnScore: Float,
        earScore: Float,
        marScore: Float,
        faceDetected: Boolean
    ): DetectionScores {

        if (!faceDetected) {
            // No face → decay scores, don't increment frames
            eyeScoreSmooth *= 0.9f
            mouthScoreSmooth *= 0.9f
            eyeDrowsyFrames = 0
            mouthYawnFrames = 0
            currentState = DetectionState.ALERT

            return DetectionScores(
                state = DetectionState.ALERT,
                smoothedEyeScore = eyeScoreSmooth,
                smoothedMouthScore = mouthScoreSmooth,
                faceDetected = false
            )
        }

        // ================= FUSION (same as Python) =================
        val fusedEye = W_EYE_CNN * eyeCnnScore + W_EYE_EAR * earScore
        val fusedMouth = W_MOUTH_CNN * mouthCnnScore + W_MOUTH_MAR * marScore

        // ================= EMA SMOOTHING =================
        eyeScoreSmooth = (1 - EYE_ALPHA) * eyeScoreSmooth + EYE_ALPHA * fusedEye
        mouthScoreSmooth = (1 - MOUTH_ALPHA) * mouthScoreSmooth + MOUTH_ALPHA * fusedMouth

        // ================= FRAME COUNTING =================
        val drowsyThresh = prefs.drowsyThreshold
        val yawnThresh = prefs.yawnThreshold
        val drowsyFrameThresh = prefs.drowsyFrameThreshold
        val yawnFrameThresh = prefs.yawnFrameThreshold

        if (eyeScoreSmooth > drowsyThresh) {
            eyeDrowsyFrames++
        } else {
            eyeDrowsyFrames = 0
        }

        if (mouthScoreSmooth > yawnThresh) {
            mouthYawnFrames++
        } else {
            mouthYawnFrames = 0
        }

        // ================= STATE DECISION =================
        // Cooldown only prevents RE-TRIGGERING after recovery, NOT during active drowsiness.
        // The alarm stays active as long as the driver remains drowsy.
        val currentTime = System.currentTimeMillis()
        val cooldownElapsed = currentTime - lastAlertEndTime > DROWSY_COOLDOWN_MS

        val previousState = currentState

        currentState = when {
            // Yawning has higher priority
            mouthYawnFrames >= yawnFrameThresh -> {
                if (cooldownElapsed) DetectionState.YAWNING else DetectionState.ALERT
            }

            // Drowsy check — no cooldown suppression while actively drowsy
            eyeDrowsyFrames >= drowsyFrameThresh -> {
                if (cooldownElapsed) DetectionState.DROWSY else DetectionState.ALERT
            }

            else -> DetectionState.ALERT
        }

        // Track when alert period ends (for cooldown)
        if (previousState.isWarning() && !currentState.isWarning()) {
            lastAlertEndTime = currentTime
        }

        return DetectionScores(
            eyeCnnScore = eyeCnnScore,
            mouthCnnScore = mouthCnnScore,
            earScore = earScore,
            marScore = marScore,
            fusedEyeScore = fusedEye,
            fusedMouthScore = fusedMouth,
            smoothedEyeScore = eyeScoreSmooth,
            smoothedMouthScore = mouthScoreSmooth,
            eyeDrowsyFrames = eyeDrowsyFrames,
            mouthYawnFrames = mouthYawnFrames,
            state = currentState,
            faceDetected = true
        )
    }

    /** Reset all state (call when starting a new detection session). */
    fun reset() {
        eyeScoreSmooth = 0f
        mouthScoreSmooth = 0f
        eyeDrowsyFrames = 0
        mouthYawnFrames = 0
        lastAlertEndTime = 0L
        currentState = DetectionState.ALERT
    }

    fun getCurrentState(): DetectionState = currentState
}
