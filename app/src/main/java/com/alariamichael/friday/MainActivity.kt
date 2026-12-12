package com.alariamichael.friday

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.GeneralSecurityException
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val messages = mutableListOf<Pair<String, String>>()
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private lateinit var transcript: TextView
    private lateinit var prompt: EditText
    private lateinit var apiKey: EditText
    private lateinit var batteryStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech?.language = Locale.getDefault()
            }
        }
        buildScreen()
        updateBatteryStatus()
    }

    private fun buildScreen() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        val scroll = ScrollView(this)
        transcript = TextView(this).apply { text = "FRIDAY is ready. Add your API key to begin." }
        scroll.addView(transcript)
        content.addView(scroll, LinearLayout.LayoutParams(0, 0, 1f))

        batteryStatus = TextView(this)
        content.addView(batteryStatus)

        apiKey = EditText(this).apply {
            hint = "Anthropic API key (stored encrypted on this device)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        try {
            if (CredentialStore.load(this) != null) {
                apiKey.hint = "API key saved on this device"
            }
        } catch (error: GeneralSecurityException) {
            appendLine("FRIDAY: Could not read the saved API key: ${error.message}")
        }
        content.addView(apiKey)
        content.addView(Button(this).apply {
            text = "Save API key"
            setOnClickListener { saveApiKey() }
        })

        prompt = EditText(this).apply { hint = "Ask FRIDAY something" }
        content.addView(prompt)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply {
            text = "Send"
            setOnClickListener { sendMessage() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(Button(this).apply {
            text = "Speak"
            setOnClickListener { startListening() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(actions)
        setContentView(content)
    }

    private fun saveApiKey() {
        val value = apiKey.text.toString().trim()
        if (value.isBlank()) {
            Toast.makeText(this, "Enter your Anthropic API key first.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            CredentialStore.save(this, value)
            apiKey.text.clear()
            apiKey.hint = "API key saved on this device"
            Toast.makeText(this, "API key saved securely on this device.", Toast.LENGTH_LONG).show()
        } catch (error: GeneralSecurityException) {
            appendLine("FRIDAY: Could not save the API key: ${error.message}")
        }
    }

    private fun sendMessage() {
        val text = prompt.text.toString().trim()
        if (text.isEmpty()) return
        val key = try {
            CredentialStore.load(this)
        } catch (error: GeneralSecurityException) {
            appendLine("FRIDAY: Could not read the saved API key: ${error.message}")
            return
        }
        if (key.isNullOrBlank()) {
            appendLine("FRIDAY: Save your Anthropic API key before asking a question.")
            return
        }

        prompt.text.clear()
        messages.add("user" to text)
        appendLine("You: $text")
        val requestHistory = messages.takeLast(20).toList()
        worker.execute {
            try {
                val answer = askClaude(key, requestHistory)
                runOnUiThread {
                    messages.add("assistant" to answer)
                    while (messages.size > 20) messages.removeAt(0)
                    appendLine("FRIDAY: $answer")
                    textToSpeech?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "friday-answer")
                }
            } catch (error: IOException) {
                runOnUiThread { appendLine("FRIDAY: ${error.message}") }
            } catch (error: org.json.JSONException) {
                runOnUiThread { appendLine("FRIDAY: The model returned an unreadable response.") }
            }
        }
    }

    @Throws(IOException::class, org.json.JSONException::class)
    private fun askClaude(key: String, history: List<Pair<String, String>>): String {
        val requestMessages = JSONArray()
        history.forEach { (role, content) ->
            requestMessages.put(JSONObject().put("role", role).put("content", content))
        }
        val body = JSONObject()
            .put("model", "claude-3-5-haiku-latest")
            .put("max_tokens", 1024)
            .put("system", "You are FRIDAY, a helpful personal assistant. Be clear and honest about uncertainty.")
            .put("messages", requestMessages)

        val connection = (URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 60000
            doOutput = true
            setRequestProperty("content-type", "application/json")
            setRequestProperty("x-api-key", key)
            setRequestProperty("anthropic-version", "2023-06-01")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val responseStream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = responseStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IOException("Anthropic API returned HTTP $status: $responseText")
            }
            val content = JSONObject(responseText).getJSONArray("content")
            val textBlocks = (0 until content.length()).mapNotNull { index ->
                val block = content.getJSONObject(index)
                if (block.optString("type") == "text") block.optString("text") else null
            }
            return textBlocks.joinToString("\n").ifBlank {
                throw IOException("Anthropic returned no text response.")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            appendLine("FRIDAY: Speech recognition is unavailable on this device.")
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
            return
        }
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onError(error: Int) {
                    runOnUiThread { appendLine("FRIDAY: Speech recognition stopped (error $error).") }
                }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    runOnUiThread {
                        if (!spoken.isNullOrBlank()) {
                            prompt.setText(spoken)
                            sendMessage()
                        }
                    }
                }
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            })
        }
    }

    private fun updateBatteryStatus() {
        val battery = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else null
        batteryStatus.text = percent?.let { "Phone battery: $it%" } ?: "Phone battery: unavailable"
    }

    private fun appendLine(line: String) {
        transcript.append("\n\n$line")
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        textToSpeech?.shutdown()
        worker.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_AUDIO = 1
    }
}
