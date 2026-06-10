package com.drowsiness.detector.util

import android.graphics.Bitmap
import com.drowsiness.detector.data.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.*
import javax.activation.DataHandler
import javax.mail.*
import javax.mail.internet.*
import javax.mail.util.ByteArrayDataSource

/**
 * Email sender utility using Jakarta Mail (SMTP).
 *
 * Mirrors the Python send_email() function:
 * - Sends to the configured receiver email
 * - Attaches a screenshot of the alert frame
 * - Includes driver's GPS location with Google Maps link
 * - Uses Gmail SMTP with TLS
 *
 * NOTE: Requires a valid Gmail account with App Password for the sender.
 * The receiver email is collected during onboarding.
 */
class EmailSender(private val prefs: PreferenceManager) {

    companion object {
        private const val SMTP_HOST = "smtp.gmail.com"
        private const val SMTP_PORT = "587"
    }

    /**
     * Send a drowsiness alert email with an optional screenshot attachment
     * and driver's location.
     * Runs on IO dispatcher (call from coroutine).
     *
     * @param alertType "Drowsy" or "Yawning"
     * @param screenshot Optional bitmap to attach as alert.jpg
     * @param location Optional driver location to include in the email
     * @return true if sent successfully, false otherwise
     */
    suspend fun sendAlert(
        alertType: String,
        screenshot: Bitmap? = null,
        location: LocationHelper.DriverLocation? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val senderEmail = prefs.senderEmail
        val senderPassword = prefs.senderPassword
        val receiverEmail = prefs.receiverEmail

        // Skip if email not configured
        if (senderEmail.isBlank() || senderPassword.isBlank() || receiverEmail.isBlank()) {
            return@withContext false
        }

        try {
            val properties = Properties().apply {
                put("mail.smtp.auth", "true")
                put("mail.smtp.starttls.enable", "true")
                put("mail.smtp.host", SMTP_HOST)
                put("mail.smtp.port", SMTP_PORT)
                put("mail.smtp.connectiontimeout", "10000")
                put("mail.smtp.timeout", "10000")
            }

            val session = Session.getInstance(properties, object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication {
                    return PasswordAuthentication(senderEmail, senderPassword)
                }
            })

            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val timestamp = dateFormat.format(Date())

            // Build email body with location info
            val bodyBuilder = StringBuilder()
            bodyBuilder.appendLine("⚠️ DROWSINESS ALERT")
            bodyBuilder.appendLine()
            bodyBuilder.appendLine("The driver appears to be drowsy or has been yawning.")
            bodyBuilder.appendLine("Status: $alertType")
            bodyBuilder.appendLine("Time: $timestamp")
            bodyBuilder.appendLine()

            if (location != null) {
                bodyBuilder.appendLine("📍 Driver's Location:")
                bodyBuilder.appendLine("   Address : ${location.address}")
                if (location.city.isNotBlank()) {
                    bodyBuilder.appendLine("   City    : ${location.city}")
                }
                if (location.state.isNotBlank()) {
                    bodyBuilder.appendLine("   State   : ${location.state}")
                }
                if (location.country.isNotBlank()) {
                    bodyBuilder.appendLine("   Country : ${location.country}")
                }
                bodyBuilder.appendLine("   Coords  : ${location.latitude}, ${location.longitude}")
                bodyBuilder.appendLine()
                bodyBuilder.appendLine("🗺️ Google Maps: ${location.mapsLink}")
            } else {
                bodyBuilder.appendLine("📍 Location: Could not determine driver's location.")
                bodyBuilder.appendLine("   (Location permission may not be granted)")
            }

            bodyBuilder.appendLine()
            bodyBuilder.appendLine("Please check on the driver immediately.")
            bodyBuilder.appendLine()
            bodyBuilder.appendLine("— Drowsiness Detector App")

            val message = MimeMessage(session).apply {
                setFrom(InternetAddress(senderEmail))
                setRecipients(Message.RecipientType.TO, InternetAddress.parse(receiverEmail))
                subject = "🚨 Drowsiness Alert – $alertType Detected"
            }

            val multipart = MimeMultipart()

            // Text body
            val textPart = MimeBodyPart().apply {
                setText(bodyBuilder.toString())
            }
            multipart.addBodyPart(textPart)

            // Attach screenshot if available
            if (screenshot != null) {
                val stream = ByteArrayOutputStream()
                screenshot.compress(Bitmap.CompressFormat.JPEG, 85, stream)
                val imageData = stream.toByteArray()

                val imagePart = MimeBodyPart().apply {
                    dataHandler = DataHandler(
                        ByteArrayDataSource(imageData, "image/jpeg")
                    )
                    fileName = "alert.jpg"
                }
                multipart.addBodyPart(imagePart)
            }

            message.setContent(multipart)

            Transport.send(message)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
