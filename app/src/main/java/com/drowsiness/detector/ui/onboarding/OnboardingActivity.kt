package com.drowsiness.detector.ui.onboarding

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.drowsiness.detector.R
import com.drowsiness.detector.data.PreferenceManager
import com.drowsiness.detector.databinding.ActivityOnboardingBinding
import com.drowsiness.detector.ui.MainActivity

/**
 * First-launch onboarding screen that collects the user's email address
 * for receiving drowsiness alerts.
 *
 * If onboarding is already complete, redirects to MainActivity immediately.
 */
class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding
    private lateinit var prefs: PreferenceManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = PreferenceManager(this)

        // Skip if already onboarded
        if (prefs.isOnboardingComplete) {
            navigateToMain()
            return
        }

        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
    }

    private fun setupUI() {
        // Animate elements in
        binding.iconShield.alpha = 0f
        binding.iconShield.animate().alpha(1f).setDuration(800).start()

        binding.titleText.alpha = 0f
        binding.titleText.animate().alpha(1f).setDuration(800).setStartDelay(200).start()

        binding.subtitleText.alpha = 0f
        binding.subtitleText.animate().alpha(1f).setDuration(800).setStartDelay(400).start()

        binding.emailCard.alpha = 0f
        binding.emailCard.animate().alpha(1f).translationY(0f)
            .setDuration(600).setStartDelay(600).start()
        binding.emailCard.translationY = 50f

        binding.btnContinue.alpha = 0f
        binding.btnContinue.animate().alpha(1f).setDuration(600).setStartDelay(800).start()

        binding.btnContinue.setOnClickListener {
            validateAndProceed()
        }

        binding.btnSkip.setOnClickListener {
            // Allow skipping but warn
            prefs.isOnboardingComplete = true
            navigateToMain()
        }
    }

    private fun validateAndProceed() {
        val email = binding.emailInput.text.toString().trim()

        if (email.isEmpty()) {
            binding.emailInputLayout.error = "Please enter an email address"
            return
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.emailInputLayout.error = "Please enter a valid email address"
            return
        }

        binding.emailInputLayout.error = null

        // Save email and mark onboarding complete
        prefs.receiverEmail = email
        prefs.isOnboardingComplete = true

        Toast.makeText(this, "Alert email configured!", Toast.LENGTH_SHORT).show()
        navigateToMain()
    }

    private fun navigateToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }
}
