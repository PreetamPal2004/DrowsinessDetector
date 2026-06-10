package com.drowsiness.detector

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.drowsiness.detector.data.AppDatabase

/**
 * Application class for global initialization.
 * Sets up notification channels and the Room database singleton.
 */
class DrowsinessApp : Application() {

    lateinit var database: AppDatabase
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Initialize Room database
        database = AppDatabase.getInstance(this)

        // Create notification channel for alerts
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                ALERT_CHANNEL_ID,
                "Drowsiness Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Instant alerts when drowsiness or yawning is detected"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500)
            }

            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val ALERT_CHANNEL_ID = "drowsiness_alert_channel"
        const val ALERT_NOTIFICATION_ID = 1001

        lateinit var instance: DrowsinessApp
            private set
    }
}
