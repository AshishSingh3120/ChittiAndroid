package com.chitti.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ChittiScreen() }
    }
}

@Composable
fun ChittiScreen() {
    val context = LocalContext.current
    var serviceRunning by remember { mutableStateOf(false) }

    val permissions = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted[Manifest.permission.RECORD_AUDIO] == true) {
            val intent = Intent(context, ChittiVoiceService::class.java)
            ContextCompat.startForegroundService(context, intent)
            serviceRunning = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050A14))
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "C.H.I.T.T.I.-2.0",
            color = Color(0xFF38BDF8),
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 4.sp
        )

        Box(
            modifier = Modifier
                .size(180.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF0EA5E9), Color(0xFF0369A1), Color(0xFF082F49))
                    )
                )
                .border(2.dp, if (serviceRunning) Color(0xFF22D3EE) else Color(0xFF38BDF8), CircleShape)
                .clickable {
                    if (serviceRunning) {
                        context.stopService(Intent(context, ChittiVoiceService::class.java))
                        serviceRunning = false
                    } else {
                        val hasMic = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            ContextCompat.startForegroundService(
                                context, Intent(context, ChittiVoiceService::class.java)
                            )
                            serviceRunning = true
                        } else {
                            launcher.launch(permissions)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (serviceRunning) "ACTIVE" else "TAP TO START",
                color = Color.White,
                fontSize = 14.sp,
                letterSpacing = 2.sp
            )
        }

        Text(
            text = if (serviceRunning) {
                "Listening in background. Say \"Hey Chitti\" or \"चिट्ठी\"."
            } else {
                "Tap the orb to start background wake-word service."
            },
            color = Color(0xFF7DD3FC),
            fontSize = 14.sp
        )
    }
}