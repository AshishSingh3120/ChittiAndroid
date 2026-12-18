package com.chitti.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val backendUrl = "http://10.15.172.238:8000/ask"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            var responseText by remember { mutableStateOf("Tap the mic and ask me anything...") }
            var isListening by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()

            // Speech recognition launcher
            val speechLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                isListening = false
                if (result.resultCode == RESULT_OK && result.data != null) {
                    val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    val spokenText = matches?.firstOrNull()
                    if (!spokenText.isNullOrBlank()) {
                        responseText = "You: $spokenText\n\nChitti is thinking..."
                        scope.launch {
                            val reply = askChitti(spokenText)
                            responseText = "You: $spokenText\n\nChitti: $reply"
                        }
                    } else {
                        responseText = "Didn't catch that. Tap MIC and try again."
                    }
                }
            }

            // Helper to start the mic dialog
            fun startListening() {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Chitti anything...")
                }
                isListening = true
                speechLauncher.launch(intent)
            }

            // Permission launcher
            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { isGranted ->
                if (isGranted) {
                    startListening()
                } else {
                    responseText = "Microphone permission is required."
                }
            }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFF0B0F19)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Header
                    Text(
                        text = "CHITTI 2.0",
                        color = Color(0xFF00E5FF),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )

                    // Response Card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF161D2F)),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = responseText,
                            color = Color(0xFFE2E8F0),
                            fontSize = 16.sp,
                            modifier = Modifier.padding(20.dp)
                        )
                    }

                    // Circular Mic Button
                    Button(
                        onClick = {
                            val hasPermission = ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED

                            if (hasPermission) {
                                startListening()
                            } else {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isListening) Color(0xFFFF5252) else Color(0xFF00E5FF)
                        ),
                        modifier = Modifier.size(88.dp)
                    ) {
                        Text(
                            text = if (isListening) "..." else "MIC",
                            color = Color(0xFF0B0F19),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    private suspend fun askChitti(prompt: String): String = withContext(Dispatchers.IO) {
        try {
            val url = URL(backendUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connectTimeout = 10000
                readTimeout = 30000
                doOutput = true
            }

            val jsonBody = JSONObject().put("text", prompt).toString()
            OutputStreamWriter(conn.outputStream).use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }

            val responseCode = conn.responseCode
            val stream = if (responseCode in 200..299) conn.inputStream else conn.errorStream
            val rawResponse = stream?.bufferedReader()?.use { it.readText() } ?: ""

            if (responseCode in 200..299) {
                try {
                    val json = JSONObject(rawResponse)
                    json.optString("reply", json.optString("response", rawResponse))
                } catch (_: Exception) {
                    rawResponse
                }
            } else {
                "Server error ($responseCode): $rawResponse"
            }
        } catch (e: Exception) {
            "Connection error: ${e.message}"
        }
    }
}