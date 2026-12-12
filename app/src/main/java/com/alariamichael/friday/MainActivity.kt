package com.alariamichael.friday

import android.Manifest
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Bundle
import android.speech.SpeechRecognizer
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.security.GeneralSecurityException

class MainActivity : ComponentActivity() {
    private lateinit var transcript: TextView
    private lateinit var transcriptScroll: ScrollView
    private lateinit var batteryStatus: TextView
    private lateinit var listeningStatus: TextView
    private lateinit var brandTitle: TextView
    private lateinit var ambientBackground: AmbientBackgroundView
    private lateinit var voiceCore: FridayOrbView
    private lateinit var voiceSettingsButton: Button
    private var receiverRegistered = false

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val colorName = intent?.getStringExtra(FridayListeningService.EXTRA_HUD_COLOR)
            if (colorName != null) {
                HudPalettes.fromName(colorName)?.let { palette ->
                    applyHudPalette(palette)
                    appendLine("FRIDAY: HUD color changed to ${palette.name}.")
                }
            } else {
                intent?.getStringExtra(FridayListeningService.EXTRA_STATUS)?.let(::appendLine)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        applyHudPalette(HudPalettes.load(this))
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
        if (::batteryStatus.isInitialized) {
            updateBatteryStatus()
            applyHudPalette(HudPalettes.load(this))
        }
    }

    private fun buildScreen() {
        val root = FrameLayout(this)
        ambientBackground = AmbientBackgroundView(this)
        root.addView(ambientBackground, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        ))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(28), dp(24), dp(20))
            setBackgroundColor(Color.TRANSPARENT)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brandTitle = TextView(this).apply {
            text = "FRIDAY"
            textSize = 26f
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
            letterSpacing = 0.12f
        }
        header.addView(brandTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(this).apply {
            text = "PERSONAL AI"
            textSize = 11f
            setTextColor(MUTED)
            letterSpacing = 0.12f
        })
        content.addView(header)

        listeningStatus = TextView(this).apply {
            text = "STARTING SECURE VOICE"
            textSize = 11f
            letterSpacing = 0.08f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(9), dp(16), dp(9))
        }
        content.addView(listeningStatus, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            topMargin = dp(26)
        })

        voiceCore = FridayOrbView(this)
        content.addView(voiceCore, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(220),
        ).apply {
            topMargin = dp(8)
        })
        content.addView(TextView(this).apply {
            text = "SAY  “HEY FRIDAY”\nTRY  “CHANGE HUD TO BLUE”"
            textSize = 12f
            setTextColor(TEXT)
            gravity = Gravity.CENTER
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            topMargin = dp(-4)
            bottomMargin = dp(18)
        })

        val batteryCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(15), dp(18), dp(15))
            background = rounded(CARD, dp(16).toFloat())
        }
        batteryCard.addView(TextView(this).apply {
            text = "PHONE BATTERY"
            textSize = 12f
            setTextColor(MUTED)
            letterSpacing = 0.08f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        batteryStatus = TextView(this).apply {
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        batteryCard.addView(batteryStatus)
        content.addView(batteryCard, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ))

        content.addView(TextView(this).apply {
            text = "CONVERSATION"
            textSize = 11f
            setTextColor(MUTED)
            letterSpacing = 0.12f
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            topMargin = dp(24)
            bottomMargin = dp(10)
        })

        transcriptScroll = ScrollView(this).apply {
            isFillViewport = true
            background = rounded(CARD, dp(16).toFloat())
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        transcript = TextView(this).apply {
            text = "I’m listening for “Hey Friday.” Speak naturally to ask a question."
            textSize = 15f
            setTextColor(TEXT)
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        transcriptScroll.addView(transcript)
        content.addView(transcriptScroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            1f,
        ).apply {
            bottomMargin = dp(16)
        })

        voiceSettingsButton = Button(this).apply {
            text = "VOICE SETTINGS"
            textSize = 12f
            letterSpacing = 0.08f
            isAllCaps = false
            typeface = Typeface.create("sans-serif-bold", Typeface.NORMAL)
            setPadding(dp(18), dp(14), dp(18), dp(14))
            setOnClickListener { showApiKeyDialog() }
        }
        content.addView(voiceSettingsButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ))

        root.addView(content, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        ))
        setContentView(root)
    }

    private fun applyHudPalette(palette: HudPalette) {
        if (!::ambientBackground.isInitialized) return
        ambientBackground.setPalette(palette)
        voiceCore.setPalette(palette)
        brandTitle.setTextColor(palette.highlight)
        listeningStatus.setTextColor(palette.highlight)
        listeningStatus.background = rounded(CARD, dp(18).toFloat(), palette.primary)
        voiceSettingsButton.setTextColor(BACKGROUND)
        voiceSettingsButton.background = rounded(palette.primary, dp(14).toFloat())
        batteryStatus.setTextColor(palette.highlight)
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
            listeningStatus.text = "ON-DEVICE VOICE UNAVAILABLE"
            appendLine("On-device speech recognition is unavailable. FRIDAY will not use online speech recognition.")
            return
        }
        listeningStatus.text = "ON-DEVICE VOICE • READY"
        ContextCompat.startForegroundService(this, Intent(this, FridayListeningService::class.java))
    }

    @Deprecated("Use the system permission prompt result")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_AUDIO) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                startListeningService()
            } else {
                listeningStatus.text = "MICROPHONE PERMISSION NEEDED"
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
            setPadding(dp(24), dp(8), dp(24), 0)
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
        batteryStatus.text = percent?.let { "$it%" } ?: "--"
    }

    private fun appendLine(line: String) {
        if (!::transcript.isInitialized) return
        transcript.append("\n\n$line")
        transcriptScroll.post { transcriptScroll.fullScroll(View.FOCUS_DOWN) }
        when {
            line.contains("unavailable", ignoreCase = true) -> listeningStatus.text = "VOICE UNAVAILABLE"
            line.contains("denied", ignoreCase = true) -> listeningStatus.text = "MICROPHONE OFF"
            line.startsWith("You:") -> listeningStatus.text = "THINKING"
            line.startsWith("FRIDAY:") -> listeningStatus.text = "READY FOR YOU"
        }
    }

    private fun rounded(fill: Int, radius: Float, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radius
            stroke?.let { setStroke(dp(1), it) }
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onStop() {
        if (receiverRegistered) {
            unregisterReceiver(statusReceiver)
            receiverRegistered = false
        }
        super.onStop()
    }

    companion object {
        private const val REQUEST_AUDIO = 1
        private const val BACKGROUND = 0xFF090B0E.toInt()
        private const val CARD = 0xFF171B20.toInt()
        private const val TEXT = 0xFFF4F1ED.toInt()
        private const val MUTED = 0xFF979DA5.toInt()
    }
}
