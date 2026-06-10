package com.drowsiness.detector.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity representing a single drowsiness/yawn detection event.
 * Stored in the local database for history tracking.
 */
@Entity(tableName = "detection_events")
data class DetectionEvent(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** Type of detection: "DROWSY" or "YAWNING" */
    val type: String,

    /** Eye score at the time of detection (0.0 - 1.0) */
    val eyeScore: Float,

    /** Mouth score at the time of detection (0.0 - 1.0) */
    val mouthScore: Float,

    /** Duration in seconds the state persisted */
    val durationSeconds: Int = 0,

    /** Whether an email alert was sent for this event */
    val emailSent: Boolean = false,

    /** Timestamp of when the event was detected */
    val timestamp: Long = System.currentTimeMillis()
)
