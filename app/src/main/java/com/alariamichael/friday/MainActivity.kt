package com.alariamichael.friday

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Bundle
import android.speech.SpeechRecognizer
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AlertDialog
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.PermissionChecker
import java.security.GeneralSecurityException

class MainActivity : ComponentActivity() {
    private lateinit var transcript: TextView
    private lateinit var batteryStatus: TextView
    private var receiverRegistered = false

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            intent?.getStringExtra(FridayListeningService.EXTRA_STATUS)?.let(::appendLine)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        updateBatteryStatus()
        startListeningWhenAllowed()
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            statusReceiver,
            IntentFilter(FridayListeningService.ACTION_STATUS),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }

    override fun onResume() {
        super.onResume()
        if (::batteryStatus.isInitialized) updateBatteryStatus()
    }

    private fun buildScreen() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        val scroll = ScrollView(this)
        transcript = TextView(this).apply {
            text = "FRIDAY starts listening for ‘Hey Friday’ when microphone permission is granted."
            textSize = 18f
        }
        scroll.addView(transcript)
        content.addView(scroll, LinearLayout.LayoutParams(0, 0, 1f))

        batteryStatus = TextView(this)
        content.addView(batteryStatus)
        content.addView(Button(this).apply {
            text = "Voice settings"
            setOnClickListener { showApiKeyDialog() }
        })
        setContentView(content)
    }

    private fun startListeningWhenAllowed() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            appendLine("Allow microphone access so FRIDAY can hear its wake phrase.")
            return
        }
        startListeningService()
    }

    private fun startListeningService() {
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            appendLine("On-device speech recognition is unavailable. FRIDAY will not use online speech recognition.")
            return
        }
        ContextCompat.startForegroundService(this, Intent(this, FridayListeningService::class.java))
    }

    @Deprecated("Use the system permission prompt result")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_AUDIO) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                startListeningService()
            } else {
                appendLine("Microphone permission was denied. FRIDAY cannot listen for the wake phrase.")
            }
        }
    }

    private fun showApiKeyDialog() {
        val field = EditText(this).apply {
            hint = "Anthropic API key"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val container = LinearLayout(this).apply {
            setPadding(32, 8, 32, 0)
            addView(field, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        AlertDialog.Builder(this)
            .setTitle("FRIDAY voice settings")
            .setMessage("Enter or replace the Claude API key. It is encrypted on this device.")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val value = field.text.toString().trim()
                if (value.isBlank()) {
                    Toast.makeText(this, "Enter an API key to save it.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                try {
                    CredentialStore.save(this, value)
                    Toast.makeText(this, "API key saved on this device.", Toast.LENGTH_LONG).show()
                } catch (error: GeneralSecurityException) {
                    appendLine("Could not save the API key: ${error.message}")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateBatteryStatus() {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else null
        batteryStatus.text = percent?.let { "Phone battery: $it%" } ?: "Phone battery: unavailable"
    }

    private fun appendLine(line: String) {
        if (::transcript.isInitialized) transcript.append("\n\n$line")
    }

    override fun onStop() {
        if (receiverRegistered) {
            unregisterReceiver(statusReceiver)
            receiverRegistered = false
        }
        super.onStop()
    }

    companion object {
        private const val REQUEST_AUDIO = 1
    }
}
