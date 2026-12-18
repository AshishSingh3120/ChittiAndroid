package com.chitti.assistant

import android.app.*
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*

class ChittiVoiceService : Service() {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var recognizer: SpeechRecognizer? = null
    private var isAwake = false
    private var isProcessing = false

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        setupRecognizer()
        startListening()
    }

    private fun startForegroundNotification() {
        val channelId = "chitti_voice_channel"
        val channel = NotificationChannel(
            channelId,
            "Chitti 2.0 Assistant",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Chitti 2.0 Active")
            .setContentText("Say \"Hey Chitti\" or \"चिट्ठी\" to talk")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

        startForeground(1, notification)
    }

    private fun setupRecognizer() {
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}

                override fun onError(error: Int) {
                    if (!isProcessing) restartListening()
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim() ?: ""

                    handleTranscript(spoken)
                }
            })
        }
    }

    private fun handleTranscript(text: String) {
        if (text.isEmpty()) {
            restartListening()
            return
        }

        val lower = text.lowercase()
        val triggered = lower.contains("chitti") || text.contains("चिट्ठी") || lower.contains("hey chitti")

        if (!isAwake && !triggered) {
            restartListening()
            return
        }

        isAwake = true
        isProcessing = true

        val isImage = Regex("photo|picture|image|draw|tasveer|तस्वीर|फोटो|पिक्चर|बनाओ", RegexOption.IGNORE_CASE)
            .containsMatchIn(text)

        scope.launch {
            val reply = if (isImage) {
                val (msg, _) = ChittiClient.generateImage(text)
                msg
            } else {
                ChittiClient.ask(text)
            }

            ChittiClient.speak(this@ChittiVoiceService, reply) {
                isProcessing = false
                restartListening()
            }
        }
    }

    private fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
        }
        try {
            recognizer?.startListening(intent)
        } catch (_: Exception) {}
    }

    private fun restartListening() {
        scope.launch {
            delay(400)
            startListening()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        ChittiClient.stopSpeaking()
        recognizer?.destroy()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}