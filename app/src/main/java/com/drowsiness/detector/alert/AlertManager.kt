package com.drowsiness.detector.alert

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.*
import androidx.core.app.NotificationCompat
import com.drowsiness.detector.DrowsinessApp
import com.drowsiness.detector.R
import com.drowsiness.detector.detection.DetectionState
import com.drowsiness.detector.ui.detection.DetectionActivity

/**
 * Manages all alert mechanisms when drowsiness/yawning is detected:
 * - Sound alarm (beep.mp3 looping)
 * - Device vibration
 * - Push notification
 *
 * Mirrors the Python alarm logic:
 *   - Start alarm when state != ALERT
 *   - Stop alarm when state returns to ALERT
 */
class AlertManager(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var isAlarmOn = false

    private val notificationManager: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager =
                context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    /**
     * Update alert state based on detection result.
     * Called every frame from the detection loop.
     */
    fun onDetectionUpdate(state: DetectionState) {
        if (state.isWarning()) {
            startAlert(state)
        } else {
            stopAlert()
        }
    }

    private fun startAlert(state: DetectionState) {
        // Start sound alarm (loop)
        if (!isAlarmOn) {
            try {
                mediaPlayer = MediaPlayer.create(context, R.raw.beep)
                mediaPlayer?.isLooping = true
                mediaPlayer?.start()
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // Vibrate with pattern: wait 0ms, vibrate 500ms, pause 200ms, vibrate 500ms
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0, 500, 200, 500),
                            0 // repeat at index 0
                        )
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(longArrayOf(0, 500, 200, 500), 0)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            isAlarmOn = true
        }

        // Show/update notification
        showNotification(state)
    }

    fun stopAlert() {
        if (isAlarmOn) {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
                mediaPlayer = null
            } catch (e: Exception) {
                e.printStackTrace()
            }

            try {
                vibrator?.cancel()
            } catch (e: Exception) {
                e.printStackTrace()
            }

            isAlarmOn = false
            notificationManager.cancel(DrowsinessApp.ALERT_NOTIFICATION_ID)
        }
    }

    private fun showNotification(state: DetectionState) {
        val intent = Intent(context, DetectionActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when (state) {
            DetectionState.DROWSY -> "⚠️ Drowsiness Detected!"
            DetectionState.YAWNING -> "⚠️ Yawning Detected!"
            else -> "Alert"
        }

        val message = when (state) {
            DetectionState.DROWSY -> "Driver appears drowsy. Please take a break!"
            DetectionState.YAWNING -> "Frequent yawning detected. Consider resting."
            else -> ""
        }

        val notification = NotificationCompat.Builder(context, DrowsinessApp.ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alert)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(pendingIntent)
            .setAutoCancel(false)
            .setOngoing(true)
            .build()

        notificationManager.notify(DrowsinessApp.ALERT_NOTIFICATION_ID, notification)
    }

    fun isAlarmActive(): Boolean = isAlarmOn

    fun release() {
        stopAlert()
        mediaPlayer?.release()
        mediaPlayer = null
    }
}
