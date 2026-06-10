package com.drowsiness.detector.data

import android.content.Context
import android.content.SharedPreferences

/**
 * SharedPreferences wrapper for app settings.
 * Stores receiver email, sender email config, and detection thresholds.
 */
class PreferenceManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ==================== ONBOARDING ====================

    var isOnboardingComplete: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETE, value).apply()

    // ==================== EMAIL CONFIG ====================

    /** The receiver email address (who gets the drowsiness alert) */
    var receiverEmail: String
        get() = prefs.getString(KEY_RECEIVER_EMAIL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_RECEIVER_EMAIL, value).apply()

    /** The sender email address (Gmail account used to send alerts) */
    var senderEmail: String
        get() = prefs.getString(KEY_SENDER_EMAIL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SENDER_EMAIL, value).apply()

    /** The sender email app password */
    var senderPassword: String
        get() = prefs.getString(KEY_SENDER_PASSWORD, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SENDER_PASSWORD, value).apply()

    // ==================== DETECTION THRESHOLDS ====================

    var drowsyThreshold: Float
        get() = prefs.getFloat(KEY_DROWSY_THRESH, 0.65f)
        set(value) = prefs.edit().putFloat(KEY_DROWSY_THRESH, value).apply()

    var yawnThreshold: Float
        get() = prefs.getFloat(KEY_YAWN_THRESH, 0.65f)
        set(value) = prefs.edit().putFloat(KEY_YAWN_THRESH, value).apply()

    var drowsyFrameThreshold: Int
        get() = prefs.getInt(KEY_DROWSY_FRAMES, 10)
        set(value) = prefs.edit().putInt(KEY_DROWSY_FRAMES, value).apply()

    var yawnFrameThreshold: Int
        get() = prefs.getInt(KEY_YAWN_FRAMES, 10)
        set(value) = prefs.edit().putInt(KEY_YAWN_FRAMES, value).apply()

    // ==================== STATS ====================

    var totalSessions: Int
        get() = prefs.getInt(KEY_TOTAL_SESSIONS, 0)
        set(value) = prefs.edit().putInt(KEY_TOTAL_SESSIONS, value).apply()

    fun incrementSessions() {
        totalSessions = totalSessions + 1
    }

    companion object {
        private const val PREFS_NAME = "drowsiness_prefs"

        private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
        private const val KEY_RECEIVER_EMAIL = "receiver_email"
        private const val KEY_SENDER_EMAIL = "sender_email"
        private const val KEY_SENDER_PASSWORD = "sender_password"
        private const val KEY_DROWSY_THRESH = "drowsy_threshold"
        private const val KEY_YAWN_THRESH = "yawn_threshold"
        private const val KEY_DROWSY_FRAMES = "drowsy_frame_threshold"
        private const val KEY_YAWN_FRAMES = "yawn_frame_threshold"
        private const val KEY_TOTAL_SESSIONS = "total_sessions"
    }
}
