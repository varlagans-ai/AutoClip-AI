package com.autoclip.ai

import android.content.ContentValues
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AutoClipApp() }
    }
}

@Composable
fun AutoClipApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var videoName by remember { mutableStateOf("Belum ada video dipilih") }
    var durationMs by remember { mutableLongStateOf(0L) }
    var status by remember { mutableStateOf("Pilih video untuk mulai") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var exportedUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            videoUri = uri
            exportedUri = null
            videoName = uri.lastPathSegment ?: "Video dipilih"
            durationMs = try {
                MediaMetadataRetriever().run {
                    setDataSource(context, uri)
                    val d = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    release()
                    d
                }
            } catch (_: Exception) { 0L }
            status = if (durationMs > 0) "Video siap diproses" else "Video dipilih"
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF9B8CFF), secondary = Color(0xFF65D6B2),
        background = Color(0xFF10111A), surface = Color(0xFF1B1D2A)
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
                            Text("BETA", modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                color = Color(0xFF65D6B2), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                item {
                    Text("Cari bagian video yang paling aktif, lalu buat klip MP4 otomatis.",
                        color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodyMedium)
                }
                item {
                    Surface(color = Color(0xFF1B1D2A), shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.VideoLibrary, null, tint = Color(0xFF9B8CFF), modifier = Modifier.size(42.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(videoName, color = Color.White, fontWeight = FontWeight.SemiBold)
                            if (durationMs > 0) Text("Durasi: ${formatDuration(durationMs)}",
                                color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = { picker.launch("video/*") }) { Text("Pilih video dari HP") }
                        }
                    }
                }
                item {
                    Text("PENGATURAN OUTPUT", color = Color(0xFF9B8CFF),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoTile("Format", "MP4")
                        InfoTile("Deteksi", "Visual")
                        InfoTile("Durasi klip", "Maks. 30 dtk")
                    }
                }
                item {
                    Button(
                        onClick = {
                            val source = videoUri ?: return@Button
                            isAnalyzing = true
                            status = "Menganalisis perubahan visual video..."
                            scope.launch {
                                try {
                                    val result = withContext(Dispatchers.IO) { analyzeAndExport(context, source) }
                                    exportedUri = result
                                    status = "Klip berhasil disimpan ke folder Movies/AutoClip AI."
                                } catch (e: Exception) {
                                    status = "Gagal memproses: ${e.message ?: "format video tidak didukung"}"
                                } finally { isAnalyzing = false }
                            }
                        },
                        enabled = videoUri != null && !isAnalyzing,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isAnalyzing) "MENGANALISIS..." else "DETEKSI & EKSPOR KLIP")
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
                            if (exportedUri != null) {
                                Spacer(Modifier.height(8.dp))
                                Text("File MP4 sudah masuk galeri.", color = Color(0xFF65D6B2))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Beta 0.2: pemilihan segmen memakai perubahan visual antar-frame (heuristik), bukan pemahaman semantik AI. Klip diekspor tanpa mengubah kualitas sumber; format vertikal dan subtitle otomatis menyusul.",
                                color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun analyzeAndExport(context: android.content.Context, uri: Uri): Uri {
    val retriever = MediaMetadataRetriever()
    retriever.setDataSource(context, uri)
    val durationUs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000L
    if (durationUs <= 0L) { retriever.release(); error("durasi video tidak terbaca") }

    val stepUs = 2_000_000L
    val scores = mutableListOf<Pair<Long, Double>>()
    var previous: android.graphics.Bitmap? = null
    var time = 0L
    while (time < durationUs) {
        val frame = retriever.getFrameAtTime(time, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        if (frame != null) {
            val old = previous
            if (old != null) scores.add(time to frameDifference(old, frame))
            previous?.recycle()
            previous = frame
        }
        time += stepUs
    }
    previous?.recycle()
    val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
    retriever.release()

    val clipUs = minOf(30_000_000L, durationUs)
    var bestStart = 0L
    var bestScore = Double.NEGATIVE_INFINITY
    var candidate = 0L
    while (candidate + clipUs <= durationUs || (durationUs <= clipUs && candidate == 0L)) {
        val score = scores.filter { it.first >= candidate && it.first <= candidate + clipUs }
            .sumOf { it.second }
        if (score > bestScore) { bestScore = score; bestStart = candidate }
        candidate += stepUs
        if (durationUs <= clipUs) break
    }
    val endUs = minOf(durationUs, bestStart + clipUs)
    val temp = File(context.cacheDir, "autoclip_${System.currentTimeMillis()}.mp4")
    trimMp4(context, uri, temp, bestStart, endUs, rotation)

    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, "AutoClip_${System.currentTimeMillis()}.mp4")
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/AutoClip AI")
    }
    val outputUri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("tidak bisa membuat file di galeri")
    context.contentResolver.openOutputStream(outputUri)?.use { out -> temp.inputStream().use { it.copyTo(out) } }
        ?: error("tidak bisa menyimpan file hasil")
    temp.delete()
    return outputUri
}

private fun frameDifference(a: android.graphics.Bitmap, b: android.graphics.Bitmap): Double {
    val w = minOf(a.width, b.width)
    val h = minOf(a.height, b.height)
    if (w == 0 || h == 0) return 0.0
    var diff = 0.0
    var count = 0
    for (y in 0 until h step maxOf(1, h / 24)) {
        for (x in 0 until w step maxOf(1, w / 24)) {
            val p = a.getPixel(x, y); val q = b.getPixel(x, y)
            diff += abs(android.graphics.Color.red(p) - android.graphics.Color.red(q)) +
                abs(android.graphics.Color.green(p) - android.graphics.Color.green(q)) +
                abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(q))
            count++
        }
    }
    return if (count == 0) 0.0 else diff / (count * 3.0)
}

private fun trimMp4(context: android.content.Context, uri: Uri, output: File, startUs: Long, endUs: Long, rotation: Int) {
    val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: error("video tidak bisa dibuka")
    val extractor = MediaExtractor()
    val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    try {
        extractor.setDataSource(pfd.fileDescriptor)
        val trackMap = mutableMapOf<Int, Int>()
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(android.media.MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                trackMap[i] = muxer.addTrack(format)
            }
        }
        if (trackMap.isEmpty()) error("track audio/video tidak ditemukan")
        if (rotation in listOf(90, 180, 270)) muxer.setOrientationHint(rotation)
        muxer.start()
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val firstSampleTimeUs = extractor.sampleTime.coerceAtLeast(0L)
        val buffer = ByteBuffer.allocate(4 * 1024 * 1024)
        val info = android.media.MediaCodec.BufferInfo()
        while (true) {
            val track = extractor.sampleTrackIndex
            if (track < 0) break
            val sampleTime = extractor.sampleTime
            if (sampleTime > endUs) break
            val dstTrack = trackMap[track]
            if (dstTrack != null) {
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.set(0, size, sampleTime - firstSampleTimeUs, extractor.sampleFlags)
                muxer.writeSampleData(dstTrack, buffer, info)
            }
            if (!extractor.advance()) break
        }
        muxer.stop()
    } finally {
        try { muxer.release() } catch (_: Exception) {}
        extractor.release()
        pfd.close()
    }
}

@Composable
private fun RowScope.InfoTile(label: String, value: String) {
    Surface(color = Color(0xFF1B1D2A), shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) {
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
