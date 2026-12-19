import android.app.SearchManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.MediaStore
package com.chitti.assistant
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private val backendUrl = "https://chittibackend.onrender.com/ask"
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var keepListening = false
    private var onSpeechResultCallback: ((String) -> Unit)? = null
    private var onListeningStateChanged: ((Boolean) -> Unit)? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("hi", "IN"))
            isTtsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED

            val maleVoice = tts?.voices?.firstOrNull { voice ->
                val name = voice.name.lowercase()
                voice.locale.language == Locale.getDefault().language &&
                    (name.contains("male") || name.contains("man") || name.contains("hi-in-x-hie") || name.contains("hi-in-x-hid"))
            } ?: tts?.voices?.firstOrNull { voice ->
                voice.name.lowercase().contains("male")
            }

            if (maleVoice != null) {
                tts?.voice = maleVoice
            }

            tts?.setPitch(0.85f)
            tts?.setSpeechRate(1.0f)

            // Automatically resume listening after Chitti finishes speaking
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (keepListening) {
                        runOnUiThread { startContinuousListening() }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (keepListening) {
                        runOnUiThread { startContinuousListening() }
                    }
                }
            })
        }
    }

    private fun setupSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    onListeningStateChanged?.invoke(true)
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    onListeningStateChanged?.invoke(false)
                }
                override fun onError(error: Int) {
                    onListeningStateChanged?.invoke(false)
                    // Restart automatically on silence/timeout if continuous mode is ON
                    if (keepListening) {
                        runOnUiThread { startContinuousListening() }
                    }
                }
                override fun onResults(results: Bundle?) {
                    onListeningStateChanged?.invoke(false)
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spokenText = matches?.firstOrNull()
                    if (!spokenText.isNullOrBlank()) {
                        onSpeechResultCallback?.invoke(spokenText)
                    } else if (keepListening) {
                        startContinuousListening()
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun startContinuousListening() {
        if (speechRecognizer == null) {
            setupSpeechRecognizer()
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            onListeningStateChanged?.invoke(false)
        }
    }

    private fun stopContinuousListening() {
        keepListening = false
        speechRecognizer?.stopListening()
        speechRecognizer?.cancel()
        onListeningStateChanged?.invoke(false)
    }

    private fun speak(text: String) {
        if (isTtsReady && text.isNotBlank()) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "chitti_reply")
        } else if (keepListening) {
            startContinuousListening()
        }
    }

    override fun onDestroy() {
        keepListening = false
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setupSpeechRecognizer()

        setContent {
            var responseText by remember { mutableStateOf("Tap the mic to start continuous listening, or type below...") }
            var imageUrl by remember { mutableStateOf<String?>(null) }
            var isListening by remember { mutableStateOf(false) }
            var textInput by remember { mutableStateOf("") }
            val scope = rememberCoroutineScope()
            val scrollState = rememberScrollState()

            fun handleUserQuery(query: String) {
                if (query.isBlank()) return
                tts?.stop()
                imageUrl = null

                // Run local device actions (play song, call contact, open app) first
                if (handleVoiceCommand(this@MainActivity, query)) {
                    responseText = "You: $query\n\nChitti: Done!"
                    if (keepListening) startContinuousListening()
                    return
                }

                responseText = "You: $query\n\nChitti is thinking..."

                scope.launch {
                    val result = askChitti(query)
                    val replyText = result.optString("reply", "")
                    val imgUrl = result.optString("image_url", "")

                    responseText = "You: $query\n\nChitti: $replyText"
                    if (imgUrl.isNotEmpty()) {
                        imageUrl = imgUrl
                    }
                    if (replyText.isNotEmpty()) {
                        speak(replyText) // Resumes listening automatically inside onDone()
                    } else if (keepListening) {
                        startContinuousListening()
                    }
                }
            }

            // Connect the headless SpeechRecognizer callbacks to Compose state
            DisposableEffect(Unit) {
                onSpeechResultCallback = { spokenText -> handleUserQuery(spokenText) }
                onListeningStateChanged = { listening -> isListening = listening }
                onDispose {
                    onSpeechResultCallback = null
                    onListeningStateChanged = null
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { isGranted ->
                if (isGranted) {
                    keepListening = true
                    startContinuousListening()
                } else {
                    responseText = "Microphone permission required."
                }
            }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFF0B0F19)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header
                    Text(
                        text = "CHITTI 2.0",
                        color = Color(0xFF00E5FF),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )

                    // Content Area
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.Top
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF161D2F)),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = responseText,
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 16.sp
                                )

                                imageUrl?.let { url ->
                                    Spacer(modifier = Modifier.height(16.dp))
                                    AsyncImage(
                                        model = url,
                                        contentDescription = "Generated Image",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(280.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF0B0F19)),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Input Area
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            placeholder = { Text("Ask or say 'generate an image of...'", color = Color(0xFF94A3B8)) },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color(0xFF161D2F),
                                unfocusedContainerColor = Color(0xFF161D2F),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                cursorColor = Color(0xFF00E5FF),
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.weight(1f),
                            maxLines = 2
                        )

                        if (textInput.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    handleUserQuery(textInput)
                                    textInput = ""
                                },
                                modifier = Modifier
                                    .size(52.dp)
                                    .background(Color(0xFF00E5FF), CircleShape)
                            ) {
                                Icon(Icons.Default.Send, contentDescription = "Send", tint = Color(0xFF0B0F19))
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (keepListening || isListening) {
                                        stopContinuousListening()
                                    } else {
                                        val hasPermission = ContextCompat.checkSelfPermission(
                                            this@MainActivity,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED

                                        if (hasPermission) {
                                            keepListening = true
                                            startContinuousListening()
                                        } else {
                                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isListening || keepListening) Color(0xFFFF5252) else Color(0xFF00E5FF)
                                ),
                                modifier = Modifier.size(52.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(
                                    text = if (isListening || keepListening) "ON" else "MIC",
                                    color = Color(0xFF0B0F19),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun askChitti(prompt: String): JSONObject = withContext(Dispatchers.IO) {
        try {
            val url = URL(backendUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connectTimeout = 15000
                readTimeout = 45000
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
                JSONObject(rawResponse)
            } else {
                JSONObject().put("reply", "Server error ($responseCode): $rawResponse")
            }
        } catch (e: Exception) {
            JSONObject().put("reply", "Connection error: ${e.message}")
        }
    }
}

fun handleVoiceCommand(context: Context, spokenText: String): Boolean {
    val text = spokenText.lowercase().trim()

    return when {
        text.startsWith("play ") -> {
            val song = text.removePrefix("play ").trim()
            DeviceActions.playSong(context, song)
            true
        }
        text.startsWith("call ") -> {
            val contact = text.removePrefix("call ").trim()
            DeviceActions.callContact(context, contact)
        }
        text.contains("open youtube") -> {
            DeviceActions.openApp(context, "com.google.android.youtube")
        }
        text.contains("open whatsapp") -> {
            DeviceActions.openApp(context, "com.whatsapp")
        }
        text.contains("open spotify") -> {
            DeviceActions.openApp(context, "com.spotify.music")
        }
        else -> false
    }
}

object DeviceActions {

    fun openApp(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } else {
            false
        }
    }

    fun playSong(context: Context, songName: String) {
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            putExtra(SearchManager.QUERY, songName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun callContact(context: Context, contactName: String): Boolean {
        val number = findPhoneNumber(context, contactName) ?: return false
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return true
    }

    private fun findPhoneNumber(context: Context, name: String): String? {
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$name%")

        context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getString(0)
            }
        }
        return null
    }
}