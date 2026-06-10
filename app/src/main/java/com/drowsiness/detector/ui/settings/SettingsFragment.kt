package com.drowsiness.detector.ui.settings

import android.os.Bundle
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.drowsiness.detector.DrowsinessApp
import com.drowsiness.detector.data.PreferenceManager
import com.drowsiness.detector.databinding.FragmentSettingsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Settings fragment for configuring:
 * - Receiver email (alert destination)
 * - Sender email + app password (SMTP credentials)
 * - Detection thresholds (drowsy, yawn)
 * - Frame thresholds
 * - Clear history
 */
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefs: PreferenceManager

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = PreferenceManager(requireContext())

        loadSettings()
        setupListeners()
    }

    private fun loadSettings() {
        binding.inputReceiverEmail.setText(prefs.receiverEmail)
        binding.inputSenderEmail.setText(prefs.senderEmail)
        binding.inputSenderPassword.setText(prefs.senderPassword)

        binding.sliderDrowsyThreshold.value = prefs.drowsyThreshold
        binding.sliderYawnThreshold.value = prefs.yawnThreshold
        binding.sliderDrowsyFrames.value = prefs.drowsyFrameThreshold.toFloat()
        binding.sliderYawnFrames.value = prefs.yawnFrameThreshold.toFloat()

        updateThresholdLabels()
    }

    private fun setupListeners() {
        // Save email settings
        binding.btnSaveEmail.setOnClickListener {
            saveEmailSettings()
        }

        // Threshold sliders
        binding.sliderDrowsyThreshold.addOnChangeListener { _, value, _ ->
            prefs.drowsyThreshold = value
            updateThresholdLabels()
        }

        binding.sliderYawnThreshold.addOnChangeListener { _, value, _ ->
            prefs.yawnThreshold = value
            updateThresholdLabels()
        }

        binding.sliderDrowsyFrames.addOnChangeListener { _, value, _ ->
            prefs.drowsyFrameThreshold = value.toInt()
            updateThresholdLabels()
        }

        binding.sliderYawnFrames.addOnChangeListener { _, value, _ ->
            prefs.yawnFrameThreshold = value.toInt()
            updateThresholdLabels()
        }

        // Reset thresholds
        binding.btnResetThresholds.setOnClickListener {
            prefs.drowsyThreshold = 0.65f
            prefs.yawnThreshold = 0.65f
            prefs.drowsyFrameThreshold = 10
            prefs.yawnFrameThreshold = 10
            loadSettings()
            Toast.makeText(requireContext(), "Thresholds reset to defaults", Toast.LENGTH_SHORT).show()
        }

        // Clear history
        binding.btnClearHistory.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Clear History")
                .setMessage("Are you sure you want to delete all detection history? This cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear") { _, _ ->
                    lifecycleScope.launch(Dispatchers.IO) {
                        DrowsinessApp.instance.database.detectionEventDao().deleteAll()
                    }
                    Toast.makeText(requireContext(), "History cleared", Toast.LENGTH_SHORT).show()
                }
                .show()
        }
    }

    private fun saveEmailSettings() {
        val receiverEmail = binding.inputReceiverEmail.text.toString().trim()
        val senderEmail = binding.inputSenderEmail.text.toString().trim()
        val senderPassword = binding.inputSenderPassword.text.toString().trim()

        // Validate receiver email
        if (receiverEmail.isNotBlank() && !Patterns.EMAIL_ADDRESS.matcher(receiverEmail).matches()) {
            binding.layoutReceiverEmail.error = "Invalid email address"
            return
        }
        binding.layoutReceiverEmail.error = null

        // Validate sender email
        if (senderEmail.isNotBlank() && !Patterns.EMAIL_ADDRESS.matcher(senderEmail).matches()) {
            binding.layoutSenderEmail.error = "Invalid email address"
            return
        }
        binding.layoutSenderEmail.error = null

        prefs.receiverEmail = receiverEmail
        prefs.senderEmail = senderEmail
        prefs.senderPassword = senderPassword

        Toast.makeText(requireContext(), "Email settings saved", Toast.LENGTH_SHORT).show()
    }

    private fun updateThresholdLabels() {
        binding.labelDrowsyThreshold.text = String.format("Drowsy Threshold: %.2f", prefs.drowsyThreshold)
        binding.labelYawnThreshold.text = String.format("Yawn Threshold: %.2f", prefs.yawnThreshold)
        binding.labelDrowsyFrames.text = "Drowsy Frame Count: ${prefs.drowsyFrameThreshold}"
        binding.labelYawnFrames.text = "Yawn Frame Count: ${prefs.yawnFrameThreshold}"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
