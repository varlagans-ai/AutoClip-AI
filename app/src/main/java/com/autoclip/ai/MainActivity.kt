package com.autoclip.ai

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.media.MediaMetadataRetriever

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AutoClipApp() }
    }
}

@Composable
fun AutoClipApp() {
    val context = LocalContext.current
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var videoName by remember { mutableStateOf("Belum ada video dipilih") }
    var durationMs by remember { mutableLongStateOf(0L) }
    var status by remember { mutableStateOf("Pilih video untuk mulai") }
    var isAnalyzing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            videoUri = uri
            videoName = uri.lastPathSegment ?: "Video dipilih"
            durationMs = try {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, uri)
                val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                retriever.release()
                d
            } catch (_: Exception) { 0L }
            status = if (durationMs > 0) "Video siap dianalisis" else "Video dipilih"
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF9B8CFF),
        secondary = Color(0xFF65D6B2),
        background = Color(0xFF10111A),
        surface = Color(0xFF1B1D2A)
    )) {
        Scaffold(containerColor = Color(0xFF10111A)) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFF9B8CFF))
                        Spacer(Modifier.width(8.dp))
                        Text("AUTOCLIP AI", style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black, color = Color.White)
                        Spacer(Modifier.weight(1f))
                        Surface(color = Color(0xFF173C34), shape = RoundedCornerShape(50)) {
                            Text("GRATIS", modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                color = Color(0xFF65D6B2), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                item {
                    Text("Ubah video panjang jadi klip pendek yang menarik.",
                        color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodyMedium)
                }
                item {
                    Surface(color = Color(0xFF1B1D2A), shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.VideoLibrary, null, tint = Color(0xFF9B8CFF),
                                modifier = Modifier.size(42.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(videoName, color = Color.White, fontWeight = FontWeight.SemiBold)
                            if (durationMs > 0) {
                                Text("Durasi: ${formatDuration(durationMs)}",
                                    color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = { picker.launch("video/*") }) {
                                Text("Pilih video dari HP")
                            }
                        }
                    }
                }
                item {
                    Text("PENGATURAN KLIP", color = Color(0xFF9B8CFF),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoTile("Format", "9:16")
                        InfoTile("Bahasa", "Indonesia")
                        InfoTile("Output", "MP4")
                    }
                }
                item {
                    Button(
                        onClick = {
                            isAnalyzing = true
                            status = "Fondasi pemilih video sudah siap. Mesin analisis hook AI lokal sedang disiapkan."
                            isAnalyzing = false
                        },
                        enabled = videoUri != null && !isAnalyzing,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isAnalyzing) "Memproses..." else "MULAI AUTOCLIP")
                    }
                }
                item {
                    Surface(color = Color(0xFF1B1D2A), shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("STATUS", color = Color(0xFF9B8CFF),
                                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Text(status, color = Color.White)
                            Spacer(Modifier.height(8.dp))
                            Text("Versi 0.1 adalah kerangka awal: pemilihan video dan pembacaan durasi sudah dibuat. Analisis hook, subtitle lokal, pemotongan otomatis, dan ekspor akan ditambahkan pada tahap berikutnya.",
                                color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.InfoTile(label: String, value: String) {
    Surface(color = Color(0xFF1B1D2A), shape = RoundedCornerShape(14.dp),
        modifier = Modifier.weight(1f)) {
        Column(Modifier.padding(12.dp)) {
            Text(label, color = Color(0xFFB8B9C8), style = MaterialTheme.typography.labelSmall)
            Text(value, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

private fun formatDuration(ms: Long): String {
    val total = ms / 1000
    return "%02d:%02d".format(total / 60, total % 60)
}
