package com.example.castplayer.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.castplayer.ui.theme.CastAccent
import com.example.castplayer.ui.theme.CastBackground
import com.example.castplayer.ui.theme.CastOnSurfaceMuted
import com.example.castplayer.ui.theme.CastSurface
import com.example.castplayer.ui.theme.CastSurfaceVariant

@Composable
fun Sample(
    onPlayUrl: (Uri) -> Unit = {},
    onCastUrl: (Uri) -> Unit = {}
) {
    var customUrl by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf<String?>(null) }

    fun validateAndRun(action: (Uri) -> Unit) {
        val trimmed = customUrl.trim()
        if (trimmed.isBlank() ||
            (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true) &&
                !trimmed.startsWith("rtsp://", ignoreCase = true))
        ) {
            urlError = "Enter a valid http://, https://, or rtsp:// URL"
            return
        }
        urlError = null
        action(Uri.parse(trimmed))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF171719), CastBackground))),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)) {
                Text(
                    text = "Network Stream",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Play a stream URL in Zevio or cast it to another screen",
                    style = MaterialTheme.typography.bodySmall,
                    color = CastOnSurfaceMuted
                )
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CastSurface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Open Network URL",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customUrl,
                        onValueChange = {
                            customUrl = it
                            urlError = null
                        },
                        placeholder = {
                            Text("https://example.com/video.mp4", color = CastOnSurfaceMuted)
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Link, contentDescription = null, tint = CastAccent)
                        },
                        singleLine = true,
                        isError = urlError != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CastSurfaceVariant,
                            unfocusedContainerColor = CastSurfaceVariant,
                            focusedBorderColor = CastAccent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.08f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (urlError != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = urlError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { validateAndRun(onPlayUrl) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CastAccent,
                                contentColor = Color(0xFF101012)
                            )
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { validateAndRun(onCastUrl) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Cast, contentDescription = null, tint = CastAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cast", color = Color.White)
                        }
                    }
                }
            }
        }

    }
}
