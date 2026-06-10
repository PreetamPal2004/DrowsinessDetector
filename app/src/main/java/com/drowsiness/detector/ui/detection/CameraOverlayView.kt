package com.drowsiness.detector.ui.detection

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import com.drowsiness.detector.detection.DetectionScores
import com.drowsiness.detector.detection.DetectionState

/**
 * Custom overlay view drawn on top of the camera preview.
 * Displays real-time detection scores, state indicators, and face bounding box.
 */
class CameraOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var scores: DetectionScores = DetectionScores()
    private var faceBoundingBox: Rect? = null

    // Paints
    private val statePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 64f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setShadowLayer(8f, 2f, 2f, Color.BLACK)
    }

    private val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 40f
        color = Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        setShadowLayer(6f, 1f, 1f, Color.BLACK)
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 32f
        color = Color.parseColor("#B0BEC5")
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        setShadowLayer(4f, 1f, 1f, Color.BLACK)
    }

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 28f
        color = Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    // Score bar paints
    private val barBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#33FFFFFF")
        style = Paint.Style.FILL
    }

    private val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    fun updateScores(newScores: DetectionScores, boundingBox: Rect? = null) {
        scores = newScores
        faceBoundingBox = boundingBox
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val padding = 40f
        var yPos = 80f

        // ==================== STATE BADGE ====================
        val state = scores.state
        val stateColor = when (state) {
            DetectionState.ALERT -> Color.parseColor("#4CAF50")
            DetectionState.DROWSY -> Color.parseColor("#F44336")
            DetectionState.YAWNING -> Color.parseColor("#FF9800")
        }

        // Draw state badge background
        badgePaint.color = stateColor
        val badgeRect = RectF(padding, yPos - 10, padding + 320, yPos + 60)
        canvas.drawRoundRect(badgeRect, 30f, 30f, badgePaint)

        // Draw state text
        val stateText = "${state.emoji()} ${state.displayName()}"
        statePaint.color = Color.WHITE
        statePaint.textSize = 44f
        canvas.drawText(stateText, padding + 20, yPos + 42, statePaint)

        yPos += 100f

        // ==================== FACE STATUS ====================
        if (!scores.faceDetected) {
            scorePaint.color = Color.parseColor("#FF5252")
            canvas.drawText("No face detected", padding, yPos, scorePaint)
            return
        }

        // ==================== SCORE BARS ====================
        drawScoreBar(canvas, "Eye Score", scores.smoothedEyeScore, padding, yPos, width - padding * 2)
        yPos += 70f

        drawScoreBar(canvas, "Mouth Score", scores.smoothedMouthScore, padding, yPos, width - padding * 2)
        yPos += 90f

        // ==================== FRAME COUNTERS ====================
        labelPaint.color = Color.parseColor("#B0BEC5")
        canvas.drawText("Eye Frames: ${scores.eyeDrowsyFrames}", padding, yPos, labelPaint)
        yPos += 40f
        canvas.drawText("Mouth Frames: ${scores.mouthYawnFrames}", padding, yPos, labelPaint)

        // ==================== FACE BOUNDING BOX ====================
        faceBoundingBox?.let { box ->
            boxPaint.color = stateColor
            canvas.drawRect(box, boxPaint)
        }
    }

    private fun drawScoreBar(
        canvas: Canvas,
        label: String,
        score: Float,
        x: Float,
        y: Float,
        maxWidth: Float
    ) {
        val barHeight = 20f
        val barWidth = maxWidth * 0.6f
        val barX = x + maxWidth * 0.35f

        // Label
        labelPaint.color = Color.parseColor("#E0E0E0")
        canvas.drawText(label, x, y, labelPaint)

        // Score value
        scorePaint.textSize = 34f
        scorePaint.color = Color.WHITE
        canvas.drawText(String.format("%.2f", score), barX + barWidth + 15, y, scorePaint)

        // Bar background
        val barY = y - barHeight + 5
        canvas.drawRoundRect(
            RectF(barX, barY, barX + barWidth, barY + barHeight),
            10f, 10f, barBgPaint
        )

        // Bar fill
        val fillColor = when {
            score > 0.65f -> Color.parseColor("#F44336")
            score > 0.4f -> Color.parseColor("#FF9800")
            else -> Color.parseColor("#4CAF50")
        }
        barFillPaint.color = fillColor
        val fillWidth = barWidth * score.coerceIn(0f, 1f)
        canvas.drawRoundRect(
            RectF(barX, barY, barX + fillWidth, barY + barHeight),
            10f, 10f, barFillPaint
        )
    }
}
