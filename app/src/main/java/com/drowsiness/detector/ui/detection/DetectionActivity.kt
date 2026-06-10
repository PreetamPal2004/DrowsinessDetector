package com.drowsiness.detector.ui.detection

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.drowsiness.detector.DrowsinessApp
import com.drowsiness.detector.alert.AlertManager
import com.drowsiness.detector.data.DetectionEvent
import com.drowsiness.detector.data.PreferenceManager
import com.drowsiness.detector.databinding.ActivityDetectionBinding
import com.drowsiness.detector.detection.DetectionEngine
import com.drowsiness.detector.detection.DetectionState
import com.drowsiness.detector.ml.EyeClassifier
import com.drowsiness.detector.ml.FaceLandmarkHelper
import com.drowsiness.detector.ml.MouthClassifier
import com.drowsiness.detector.util.EmailSender
import com.drowsiness.detector.util.LocationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Live detection activity using CameraX.
 *
 * Pipeline (per frame):
 * 1. CameraX ImageAnalysis → grab frame
 * 2. MediaPipe Face Mesh → detect landmarks, crop eye/mouth regions, compute EAR/MAR
 * 3. TFLite Eye CNN → drowsy probability
 * 4. TFLite Mouth CNN → yawn probability
 * 5. DetectionEngine → fuse scores, smooth, decide state
 * 6. AlertManager → trigger/stop alarms based on state
 * 7. CameraOverlayView → render scores and bounding box
 */
class DetectionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDetectionBinding
    private lateinit var prefs: PreferenceManager

    // ML components
    private lateinit var eyeClassifier: EyeClassifier
    private lateinit var mouthClassifier: MouthClassifier
    private lateinit var faceLandmarkHelper: FaceLandmarkHelper
    private lateinit var detectionEngine: DetectionEngine

    // Alert
    private lateinit var alertManager: AlertManager
    private lateinit var emailSender: EmailSender
    private lateinit var locationHelper: LocationHelper

    // Camera
    private lateinit var cameraExecutor: ExecutorService
    private var imageAnalyzer: ImageAnalysis? = null

    // State tracking for email
    private var emailSent = false
    private var alertStartTime = 0L

    // Location permission launcher
    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false
        if (fineGranted || coarseGranted) {
            Log.d(TAG, "Location permission granted")
        } else {
            Log.w(TAG, "Location permission denied — emails will not include location")
        }
    }

    companion object {
        private const val TAG = "DetectionActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep screen on during detection
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        binding = ActivityDetectionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PreferenceManager(this)

        initializeModels()
        requestLocationPermission()
        setupCamera()
        setupUI()
    }

    private fun requestLocationPermission() {
        val fineGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!fineGranted && !coarseGranted) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun initializeModels() {
        try {
            eyeClassifier = EyeClassifier(this)
            mouthClassifier = MouthClassifier(this)
            faceLandmarkHelper = FaceLandmarkHelper(this)
            detectionEngine = DetectionEngine(prefs)
            alertManager = AlertManager(this)
            emailSender = EmailSender(prefs)
            locationHelper = LocationHelper(this)
            cameraExecutor = Executors.newSingleThreadExecutor()

            Log.d(TAG, "All models initialized successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize models", e)
            Toast.makeText(this, "Failed to load ML models: ${e.message}", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun setupUI() {
        binding.btnStop.setOnClickListener {
            alertManager.stopAlert()
            finish()
        }

        binding.btnBack.setOnClickListener {
            alertManager.stopAlert()
            finish()
        }
    }

    private fun setupCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            // Preview use case
            val preview = Preview.Builder()
                .build()
                .also {
                    it.surfaceProvider = binding.cameraPreview.surfaceProvider
                }

            // Image analysis use case
            imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
                .also { analysis ->
                    analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        processFrame(imageProxy)
                    }
                }

            // Use front camera (driver-facing)
            val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    cameraSelector,
                    preview,
                    imageAnalyzer
                )
                Log.d(TAG, "Camera bound successfully")
            } catch (e: Exception) {
                Log.e(TAG, "Camera binding failed", e)
                Toast.makeText(this, "Camera error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @androidx.camera.core.ExperimentalGetImage
    private fun processFrame(imageProxy: ImageProxy) {
        try {
            val bitmap = imageProxyToBitmap(imageProxy)
            if (bitmap == null) {
                imageProxy.close()
                return
            }

            // 1. Face detection + landmark extraction
            val faceResult = faceLandmarkHelper.detectFace(bitmap)

            // 2. CNN inference (only if face detected with crops)
            var eyeCnnScore = 0f
            var mouthCnnScore = 0f

            if (faceResult.faceDetected) {
                faceResult.eyeCrop?.let { crop ->
                    eyeCnnScore = eyeClassifier.predict(crop)
                }
                faceResult.mouthCrop?.let { crop ->
                    mouthCnnScore = mouthClassifier.predict(crop)
                }
            }

            // 3. Fusion + state decision
            val detectionScores = detectionEngine.processFrame(
                eyeCnnScore = eyeCnnScore,
                mouthCnnScore = mouthCnnScore,
                earScore = faceResult.earScore,
                marScore = faceResult.marScore,
                faceDetected = faceResult.faceDetected
            )

            // 4. Update UI on main thread
            runOnUiThread {
                binding.overlayView.updateScores(
                    detectionScores,
                    faceResult.faceBoundingBox
                )

                // Update alert manager
                alertManager.onDetectionUpdate(detectionScores.state)

                // Handle state transitions for email & database
                handleStateTransition(detectionScores.state, detectionScores, bitmap)
            }

        } catch (e: Exception) {
            Log.e(TAG, "Frame processing error", e)
        } finally {
            imageProxy.close()
        }
    }

    private fun handleStateTransition(
        state: DetectionState,
        scores: com.drowsiness.detector.detection.DetectionScores,
        frameBitmap: Bitmap
    ) {
        if (state.isWarning()) {
            if (alertStartTime == 0L) {
                alertStartTime = System.currentTimeMillis()
            }

            // Send email alert (once per event, same as Python logic)
            if (!emailSent) {
                emailSent = true
                lifecycleScope.launch(Dispatchers.IO) {
                    // Get driver's location for the email
                    val driverLocation = locationHelper.getDriverLocation()

                    val success = emailSender.sendAlert(
                        alertType = state.displayName(),
                        screenshot = frameBitmap,
                        location = driverLocation
                    )
                    if (success) {
                        Log.d(TAG, "Email alert sent successfully")
                        if (driverLocation != null) {
                            Log.d(TAG, "  📍 Location: ${driverLocation.address}")
                            Log.d(TAG, "  🗺️ Maps: ${driverLocation.mapsLink}")
                        }
                    } else {
                        // Allow retry on next event
                        emailSent = success
                    }
                }
            }
        } else {
            // State returned to ALERT
            if (alertStartTime > 0) {
                // Log the event to database
                val duration = ((System.currentTimeMillis() - alertStartTime) / 1000).toInt()
                val event = DetectionEvent(
                    type = detectionEngine.getCurrentState().name,
                    eyeScore = scores.smoothedEyeScore,
                    mouthScore = scores.smoothedMouthScore,
                    durationSeconds = duration,
                    emailSent = emailSent
                )

                lifecycleScope.launch(Dispatchers.IO) {
                    DrowsinessApp.instance.database.detectionEventDao().insert(event)
                }

                alertStartTime = 0L
                emailSent = false
            }
        }
    }

    private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        return try {
            val buffer = imageProxy.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)

            val bitmap = Bitmap.createBitmap(
                imageProxy.width,
                imageProxy.height,
                Bitmap.Config.ARGB_8888
            )
            bitmap.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(bytes))

            // Rotate if needed (front camera may be rotated)
            val rotation = imageProxy.imageInfo.rotationDegrees
            if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            } else {
                bitmap
            }
        } catch (e: Exception) {
            Log.e(TAG, "Bitmap conversion failed", e)
            null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        alertManager.release()
        eyeClassifier.close()
        mouthClassifier.close()
        faceLandmarkHelper.close()
        cameraExecutor.shutdown()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
