package com.alariamichael.friday

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.GeneralSecurityException
import java.util.Locale
import java.util.concurrent.Executors

class FridayListeningService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val messages = mutableListOf<Pair<String, String>>()
    private var recognizer: SpeechRecognizer? = null
    private var speech: TextToSpeech? = null
    private var busy = false
    private var stopping = false
    private var awaitingCommandUntil = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )
        speech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                speech?.language = Locale.getDefault()
                speech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        handler.post {
                            busy = false
                            listenAgain(700)
                        }
                    }
                    @Deprecated("Deprecated by the Android API")
                    override fun onError(utteranceId: String?) {
                        handler.post {
                            busy = false
                            listenAgain(700)
                        }
                    }
                })
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            publish("On-device speech recognition is unavailable; FRIDAY stopped listening.")
            stopSelf()
            return START_NOT_STICKY
        }
        startListening()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startListening() {
        if (busy || stopping) return
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: android.os.Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
                    override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
                    override fun onError(error: Int) {
                        if (!busy && !stopping) listenAgain(1500)
                    }
                    override fun onResults(results: android.os.Bundle?) {
                        if (!stopping) {
                            val recognized = results
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                .orEmpty()
                            handleRecognizedSpeech(recognized)
                        }
                    }
                })
            }
        }
        val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            recognizer?.startListening(request)
        } catch (_: IllegalStateException) {
            listenAgain(1500)
        }
    }

    private fun handleRecognizedSpeech(rawText: String) {
        val text = rawText.replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text.isBlank()) {
            listenAgain(500)
            return
        }
        val wakePhrase = Regex("^hey\\s+friday\\b", RegexOption.IGNORE_CASE)
        val match = wakePhrase.find(text)
        val now = System.currentTimeMillis()
        val command = when {
            match != null -> text.substring(match.range.last + 1).trim().also {
                awaitingCommandUntil = if (it.isEmpty()) now + COMMAND_TIMEOUT_MS else 0L
            }
            now < awaitingCommandUntil -> text.also { awaitingCommandUntil = 0L }
            else -> null
        }
        if (command == null) {
            listenAgain(300)
        } else if (command.isBlank()) {
            publish("FRIDAY: Yes? Listening for your request.")
            speakAnswer("Yes?")
        } else {
            handleCommand(command)
        }
    }

    private fun handleCommand(command: String) {
        val palette = HudPalettes.fromVoiceCommand(command)
        if (palette != null) {
            HudPalettes.save(this, palette)
            publish("You: $command")
            publishHudColor(palette)
            speakAnswer("HUD color changed to ${palette.name}.")
            return
        }

        val key = try {
            CredentialStore.load(this)
        } catch (error: GeneralSecurityException) {
            publish("Could not read the saved API key: ${error.message}")
            speakAnswer("I couldn't read my saved API key. Please check voice settings.")
            return
        }
        if (key.isNullOrBlank()) {
            publish("Add an Anthropic API key in Voice settings before asking questions.")
            speakAnswer("Please add an Anthropic API key in my voice settings first.")
            return
        }

        busy = true
        publish("You: $command")
        val requestHistory = (messages + ("user" to command)).takeLast(20)
        worker.execute {
            try {
                val answer = askClaude(key, requestHistory)
                handler.post {
                    messages.add("user" to command)
                    messages.add("assistant" to answer)
                    while (messages.size > 20) messages.removeAt(0)
                    publish("FRIDAY: $answer")
                    speakAnswer(answer)
                }
            } catch (error: IOException) {
                handler.post {
                    publish("FRIDAY could not reach Claude: ${error.message}")
                    speakAnswer("I couldn't reach Claude. Please check the connection and try again.")
                }
            } catch (_: org.json.JSONException) {
                handler.post {
                    publish("Claude returned an unreadable response.")
                    speakAnswer("I received an unreadable response. Please try again.")
                }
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
            if (status !in 200..299) throw IOException("Anthropic API returned HTTP $status.")
            val content = JSONObject(responseText).getJSONArray("content")
            val text = (0 until content.length()).mapNotNull { index ->
                val block = content.getJSONObject(index)
                if (block.optString("type") == "text") block.optString("text") else null
            }.joinToString("\n").trim()
            if (text.isBlank()) throw IOException("Anthropic returned no text response.")
            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun speakAnswer(answer: String) {
        busy = true
        val result = speech?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "friday-answer")
        if (result == TextToSpeech.ERROR || speech == null) {
            busy = false
            listenAgain(1000)
        }
    }

    private fun listenAgain(delayMillis: Long) {
        if (stopping) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ startListening() }, delayMillis)
    }

    private fun publish(status: String) {
        sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).putExtra(EXTRA_STATUS, status))
    }

    private fun publishHudColor(palette: HudPalette) {
        sendBroadcast(
            Intent(ACTION_STATUS)
                .setPackage(packageName)
                .putExtra(EXTRA_HUD_COLOR, palette.name),
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FRIDAY microphone",
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "Shows when FRIDAY is listening for its wake phrase." }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FridayListeningService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("FRIDAY is listening")
            .setContentText("On-device wake phrase: Hey Friday")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, "Stop listening", stopIntent)
            .build()
    }

    override fun onDestroy() {
        stopping = true
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        speech?.shutdown()
        worker.shutdownNow()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STATUS = "com.alariamichael.friday.STATUS"
        const val EXTRA_STATUS = "status"
        const val EXTRA_HUD_COLOR = "hud_color"
        private const val ACTION_STOP = "com.alariamichael.friday.STOP_LISTENING"
        private const val CHANNEL_ID = "friday_listening"
        private const val NOTIFICATION_ID = 101
        private const val COMMAND_TIMEOUT_MS = 8_000L
    }
}
