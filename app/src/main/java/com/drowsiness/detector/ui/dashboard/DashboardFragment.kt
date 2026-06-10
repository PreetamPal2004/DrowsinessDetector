package com.drowsiness.detector.ui.dashboard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.drowsiness.detector.DrowsinessApp
import com.drowsiness.detector.R
import com.drowsiness.detector.data.PreferenceManager
import com.drowsiness.detector.databinding.FragmentDashboardBinding
import com.drowsiness.detector.ui.detection.DetectionActivity
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * Dashboard fragment showing:
 * - Total detection sessions
 * - Alerts today count
 * - Recent alert events
 * - "Start Detection" button
 */
class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: PreferenceManager

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val cameraGranted = permissions[Manifest.permission.CAMERA] == true
            if (cameraGranted) {
                launchDetection()
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = PreferenceManager(requireContext())

        setupDashboard()
        observeStats()
    }

    private fun setupDashboard() {
        // Greeting based on time of day
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        binding.greetingText.text = when {
            hour < 12 -> "Good Morning 🌅"
            hour < 17 -> "Good Afternoon ☀️"
            else -> "Good Evening 🌙"
        }

        // Email status
        val email = prefs.receiverEmail
        binding.emailStatus.text = if (email.isNotBlank()) {
            "Alerts → $email"
        } else {
            "No alert email configured"
        }

        // Start detection button
        binding.btnStartDetection.setOnClickListener {
            checkPermissionsAndStart()
        }

        // Animate the start button
        binding.btnStartDetection.alpha = 0f
        binding.btnStartDetection.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(600)
            .setStartDelay(300)
            .start()
        binding.btnStartDetection.translationY = 30f
    }

    private fun observeStats() {
        val db = DrowsinessApp.instance.database
        val dao = db.detectionEventDao()

        // Today's start timestamp
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = calendar.timeInMillis

        viewLifecycleOwner.lifecycleScope.launch {
            // Total sessions
            binding.statSessions.text = prefs.totalSessions.toString()

            // Alerts today
            dao.getEventCountSince(todayStart).collectLatest { count ->
                binding.statAlertsToday.text = count.toString()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            dao.getRecentEvents(5).collectLatest { events ->
                if (events.isEmpty()) {
                    binding.recentEventsContainer.visibility = View.GONE
                    binding.noEventsText.visibility = View.VISIBLE
                } else {
                    binding.recentEventsContainer.visibility = View.VISIBLE
                    binding.noEventsText.visibility = View.GONE

                    // Show last 3 events as summary
                    val dateFormat = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
                    val summary = events.take(3).joinToString("\n") { event ->
                        val icon = if (event.type == "DROWSY") "😴" else "🥱"
                        val time = dateFormat.format(Date(event.timestamp))
                        "$icon ${event.type} — $time"
                    }
                    binding.recentEventsSummary.text = summary
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            // Drowsy events total
            dao.getEventCountByTypeSince("DROWSY", 0).collectLatest { count ->
                binding.statDrowsyTotal.text = count.toString()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            // Yawn events total
            dao.getEventCountByTypeSince("YAWNING", 0).collectLatest { count ->
                binding.statYawnTotal.text = count.toString()
            }
        }
    }

    private fun checkPermissionsAndStart() {
        val permissionsNeeded = mutableListOf(Manifest.permission.CAMERA)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionsNeeded.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val permissionsToRequest = permissionsNeeded.filter {
            ContextCompat.checkSelfPermission(requireContext(), it) != PackageManager.PERMISSION_GRANTED
        }

        if (permissionsToRequest.isEmpty()) {
            launchDetection()
        } else {
            cameraPermissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    private fun launchDetection() {
        prefs.incrementSessions()
        startActivity(Intent(requireContext(), DetectionActivity::class.java))
    }

    override fun onResume() {
        super.onResume()
        // Refresh session count when returning from detection
        binding.statSessions.text = prefs.totalSessions.toString()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
