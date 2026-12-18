package com.chitti.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep any permission checks or ChittiVoiceService setup you already have here

        setContent {
            // ⬇️ PASTE THE NEW UI DESIGN RIGHT HERE ⬇️
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFF0B0F19) // Deep dark background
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
                            text = "Tap the mic and ask me anything...",
                            color = Color(0xFFE2E8F0),
                            fontSize = 16.sp,
                            modifier = Modifier.padding(20.dp)
                        )
                    }

                    // Circular Mic Button
                    Button(
                        onClick = { /* Keep your existing mic/voice service call here */ },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                        modifier = Modifier.size(88.dp)
                    ) {
                        Text("MIC", color = Color(0xFF0B0F19), fontWeight = FontWeight.Bold)
                    }
                }
            }
            // ⬆️ END OF NEW UI DESIGN ⬆️
        }
    }
}