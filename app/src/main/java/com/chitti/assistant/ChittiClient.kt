package com.chitti.assistant

import android.content.Context
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

object ChittiClient {
    // Replace with your laptop Wi-Fi IPv4 address or your https:// Render URL
    const val BASE_URL = "http://10.15.172.238:8000"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private var mediaPlayer: MediaPlayer? = null

    suspend fun ask(text: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put("text", text).toString().toRequestBody(jsonType)
        val req = Request.Builder().url("$BASE_URL/ask").post(body).build()
        client.newCall(req).execute().use { res ->
            val json = JSONObject(res.body?.string() ?: "{}")
            json.optString("reply", "कनेक्शन में दिक्कत आई।")
        }
    }

    suspend fun generateImage(text: String): Pair<String, String?> = withContext(Dispatchers.IO) {
        val body = JSONObject().put("text", text).toString().toRequestBody(jsonType)
        val req = Request.Builder().url("$BASE_URL/image").post(body).build()
        client.newCall(req).execute().use { res ->
            val json = JSONObject(res.body?.string() ?: "{}")
            Pair(json.optString("reply", "ये लीजिए।"), json.optString("image_url").ifEmpty { null })
        }
    }

    suspend fun speak(context: Context, text: String, onDone: () -> Unit) = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().put("text", text).toString().toRequestBody(jsonType)
            val req = Request.Builder().url("$BASE_URL/tts").post(body).build()
            val audioBytes = client.newCall(req).execute().use { res -> res.body?.bytes() }

            if (audioBytes == null || audioBytes.isEmpty()) {
                withContext(Dispatchers.Main) { onDone() }
                return@withContext
            }

            val tempFile = File.createTempFile("chitti_tts", ".mp3", context.cacheDir)
            tempFile.writeBytes(audioBytes)

            withContext(Dispatchers.Main) {
                mediaPlayer?.release()
                mediaPlayer = MediaPlayer().apply {
                    setDataSource(tempFile.absolutePath)
                    setOnCompletionListener {
                        tempFile.delete()
                        onDone()
                    }
                    setOnErrorListener { _, _, _ ->
                        tempFile.delete()
                        onDone()
                        true
                    }
                    prepare()
                    start()
                }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) { onDone() }
        }
    }

    fun stopSpeaking() {
        mediaPlayer?.let {
            if (it.isPlaying) it.stop()
            it.release()
        }
        mediaPlayer = null
    }
}