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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.json.JSONArray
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
    var exportedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var apiKey by remember { mutableStateOf(context.getSharedPreferences("autoclip_settings", android.content.Context.MODE_PRIVATE).getString("gemini_api_key", "") ?: "") }
    var keySaved by remember { mutableStateOf(apiKey.isNotBlank()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            videoUri = uri
            exportedUris = emptyList()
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
                    Text("AI membaca isi video, memilih momen menarik, lalu membuat klip MP4.",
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
                    Surface(color = Color(0xFF1B1D2A), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("MESIN AI GRATIS", color = Color(0xFF9B8CFF), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text("Gemini 3.5 Flash Lite menganalisis isi video dan memilih momen menarik.", color = Color.White)
                            OutlinedTextField(value = apiKey, onValueChange = {
                                apiKey = it
                                keySaved = false
                            }, modifier = Modifier.fillMaxWidth(), label = { Text("Gemini API key") },
                                placeholder = { Text("Tempel API key dari Google AI Studio") }, singleLine = true,
                                visualTransformation = PasswordVisualTransformation())
                            Button(onClick = {
                                context.getSharedPreferences("autoclip_settings", android.content.Context.MODE_PRIVATE)
                                    .edit().putString("gemini_api_key", apiKey.trim()).apply()
                                apiKey = apiKey.trim()
                                keySaved = apiKey.isNotBlank()
                                status = if (keySaved) "Gemini API key berhasil disimpan." else "API key masih kosong."
                            }, enabled = apiKey.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                                Text(if (keySaved) "API KEY TERSIMPAN" else "SIMPAN API KEY")
                            }
                            Text(if (keySaved) "API key tersimpan di penyimpanan privat aplikasi." else "Tempel API key, lalu tekan Simpan API Key.", color = if (keySaved) Color(0xFF65D6B2) else Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                            Text("Video diunggah ke Google untuk dianalisis.", color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                item {
                    Text("PENGATURAN OUTPUT", color = Color(0xFF9B8CFF),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoTile("Format", "MP4")
                        InfoTile("Deteksi", "Gemini AI")
                        InfoTile("Durasi klip", "Maks. 30 dtk")
                    }
                }
                item {
                    Button(
                        onClick = {
                            val source = videoUri ?: return@Button
                            if (apiKey.isBlank()) { status = "Masukkan Gemini API key terlebih dahulu."; return@Button }
                            isAnalyzing = true
                            status = "Menganalisis perubahan visual video..."
                            scope.launch {
                                try {
                                    val results = withContext(Dispatchers.IO) { analyzeAndExport(context, source, apiKey.trim()) }
                                    exportedUris = results
                                    status = "${results.size} klip berhasil disimpan ke folder Movies/AutoClip AI."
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
                            if (exportedUris.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text("${exportedUris.size} file MP4 sudah masuk galeri.", color = Color(0xFF65D6B2))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Beta 0.4: AI mencari beberapa momen terbaik (hingga 10 klip). Subtitle otomatis dan crop 9:16 masih dalam pengembangan.",
                                color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private data class ClipRange(val startSeconds: Long, val durationSeconds: Long, val reason: String)

private suspend fun analyzeAndExport(context: android.content.Context, uri: Uri, apiKey: String): List<Uri> {
    val clips = analyzeVideoWithGemini(context, uri, apiKey)
    if (clips.isEmpty()) error("AI tidak menemukan momen yang layak dijadikan klip.")
    val saved = mutableListOf<Uri>()
    val retriever = MediaMetadataRetriever()
    retriever.setDataSource(context, uri)
    val totalUs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000L
    val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
    retriever.release()
    if (totalUs <= 0L) error("durasi video tidak terbaca")
    for ((index, clip) in clips.withIndex()) {
        val startUs = (clip.startSeconds * 1_000_000L).coerceIn(0L, totalUs - 1L)
        val endUs = minOf(totalUs, startUs + clip.durationSeconds * 1_000_000L)
        if (endUs <= startUs) continue
        val temp = File(context.cacheDir, "autoclip_\${System.currentTimeMillis()}_$index.mp4")
        try {
            trimMp4(context, uri, temp, startUs, endUs, rotation)
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "AutoClip_\${index + 1}_\${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/AutoClip AI")
            }
            val outputUri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("tidak bisa membuat file klip \${index + 1} di galeri")
            try {
                context.contentResolver.openOutputStream(outputUri)?.use { out -> temp.inputStream().use { it.copyTo(out) } }
                    ?: error("tidak bisa menyimpan klip \${index + 1}")
                saved.add(outputUri)
            } catch (e: Exception) {
                context.contentResolver.delete(outputUri, null, null)
                throw e
            }
        } finally { temp.delete() }
    }
    return saved
}

private fun analyzeVideoWithGemini(context: android.content.Context, uri: Uri, apiKey: String): List<ClipRange> {
    val meta = MediaMetadataRetriever()
    meta.setDataSource(context, uri)
    val totalSeconds = (meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L
    val rotation = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
    meta.release()
    if (totalSeconds <= 0L) error("durasi video tidak terbaca")
    val chunkSeconds = 20L * 60L
    val allClips = mutableListOf<ClipRange>()
    val chunkCount = ((totalSeconds + chunkSeconds - 1L) / chunkSeconds).toInt()
    for (chunkIndex in 0 until chunkCount) {
        val offset = chunkIndex * chunkSeconds
        val length = minOf(chunkSeconds, totalSeconds - offset)
        val chunk = File(context.cacheDir, "autoclip_scan_\${System.currentTimeMillis()}_$chunkIndex.mp4")
        try {
            trimMp4(context, uri, chunk, offset * 1_000_000L, (offset + length) * 1_000_000L, rotation)
            allClips.addAll(uploadAndAnalyzeGeminiChunk(chunk, apiKey, offset, length))
        } finally { chunk.delete() }
    }
    val selected = mutableListOf<ClipRange>()
    for (clip in allClips.sortedByDescending { it.durationSeconds }) {
        val overlaps = selected.any {
            clip.startSeconds < it.startSeconds + it.durationSeconds &&
                it.startSeconds < clip.startSeconds + clip.durationSeconds
        }
        if (!overlaps) selected.add(clip)
        if (selected.size == 10) break
    }
    return selected.sortedBy { it.startSeconds }
}

private fun uploadAndAnalyzeGeminiChunk(local: File, apiKey: String, offsetSeconds: Long, durationSeconds: Long): List<ClipRange> {
    if (!local.exists() || local.length() == 0L) error("potongan video kosong")
    val init = (URL("https://generativelanguage.googleapis.com/upload/v1beta/files?key=$apiKey").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 30000; readTimeout = 30000; doOutput = true
        setRequestProperty("X-Goog-Upload-Protocol", "resumable")
        setRequestProperty("X-Goog-Upload-Command", "start")
        setRequestProperty("X-Goog-Upload-Header-Content-Length", local.length().toString())
        setRequestProperty("X-Goog-Upload-Header-Content-Type", "video/mp4")
        setRequestProperty("Content-Type", "application/json")
    }
    init.outputStream.use { it.write(JSONObject().put("file", JSONObject().put("display_name", local.name)).toString().toByteArray(Charsets.UTF_8)) }
    val initCode = init.responseCode
    if (initCode !in 200..299) {
        val msg = init.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $initCode"
        init.disconnect(); error("Gemini upload gagal: $msg")
    }
    val uploadUrl = init.getHeaderField("X-Goog-Upload-URL") ?: init.getHeaderField("x-goog-upload-url") ?: error("URL upload tidak ditemukan")
    init.disconnect()
    val upload = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 30000; readTimeout = 180000; doOutput = true
        setFixedLengthStreamingMode(local.length())
        setRequestProperty("X-Goog-Upload-Offset", "0")
        setRequestProperty("X-Goog-Upload-Command", "upload, finalize")
        setRequestProperty("Content-Type", "video/mp4")
    }
    local.inputStream().use { input -> upload.outputStream.use { output -> input.copyTo(output) } }
    val upCode = upload.responseCode
    val upBody = (if (upCode in 200..299) upload.inputStream else upload.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
    upload.disconnect()
    if (upCode !in 200..299) error("Upload video gagal: $upBody")
    val file = JSONObject(upBody).optJSONObject("file") ?: JSONObject(upBody)
    val name = file.optString("name")
    val fileUri = file.optString("uri")
    val mime = file.optString("mimeType", "video/mp4")
    if (name.isBlank() || fileUri.isBlank()) error("Respons upload Gemini tidak lengkap")
    var ready = false
    for (i in 0 until 48) {
        val check = URL("https://generativelanguage.googleapis.com/v1beta/$name?key=$apiKey").openConnection() as HttpURLConnection
        check.connectTimeout = 20000; check.readTimeout = 20000
        val status = check.responseCode
        val body = (if (status in 200..299) check.inputStream else check.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        check.disconnect()
        if (status !in 200..299) error("Cek video gagal: $body")
        val state = JSONObject(body).optString("state")
        if (state == "ACTIVE") { ready = true; break }
        if (state == "FAILED") error("Google gagal memproses video")
        Thread.sleep(5000)
    }
    if (!ready) error("Analisis video terlalu lama. Coba ulangi dengan jaringan stabil.")
    val prompt = """Analisis video sumber berdurasi $durationSeconds detik untuk TikTok/Reels/Shorts Indonesia. Temukan 2 sampai 4 momen TERBAIK yang berbeda, masing-masing 15-45 detik, dengan hook kuat, tips, reaksi, cerita lucu, atau informasi bernilai. Pilih rentang kontinu, hindari jeda, intro/outro, bagian kosong, dan jangan pilih momen yang saling tumpang tindih. Waktu harus relatif terhadap awal potongan video ini (0 sampai $durationSeconds). Jangan mengarang kejadian. Kembalikan HANYA JSON valid: {"clips":[{"start_seconds":12,"duration_seconds":28,"reason":"hook kuat"}]}"""
    val req = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray()
        .put(JSONObject().put("text", prompt))
        .put(JSONObject().put("file_data", JSONObject().put("mime_type", mime).put("file_uri", fileUri))))))
    val ai = (URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 30000; readTimeout = 180000; doOutput = true
        setRequestProperty("Content-Type", "application/json")
    }
    ai.outputStream.use { it.write(req.toString().toByteArray(Charsets.UTF_8)) }
    val aiCode = ai.responseCode
    val aiBody = (if (aiCode in 200..299) ai.inputStream else ai.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
    ai.disconnect()
    if (aiCode !in 200..299) error("Gemini API error: $aiBody")
    val candidates = JSONObject(aiBody).optJSONArray("candidates") ?: error("Gemini tidak memberi hasil")
    val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: error("Hasil AI kosong")
    val answer = (0 until parts.length()).joinToString("") { parts.optJSONObject(it)?.optString("text").orEmpty() }
    val json = Regex("\\\\{[\\\\s\\\\S]*\\\\}").find(answer)?.value ?: error("Format jawaban AI tidak dikenali: $answer")
    val array = JSONObject(json).optJSONArray("clips") ?: error("AI tidak mengembalikan daftar klip.")
    val result = mutableListOf<ClipRange>()
    for (i in 0 until array.length()) {
        val item = array.optJSONObject(i) ?: continue
        val start = item.optDouble("start_seconds", Double.NaN)
        val duration = item.optDouble("duration_seconds", Double.NaN)
        if (!start.isFinite() || !duration.isFinite() || start < 0 || duration < 10) continue
        val startSec = start.toLong().coerceIn(0L, durationSeconds - 1L)
        val clipDuration = duration.toLong().coerceIn(10L, 45L).coerceAtMost(durationSeconds - startSec)
        if (clipDuration >= 10L) result.add(ClipRange(offsetSeconds + startSec, clipDuration, item.optString("reason")))
    }
    return result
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
                extractor.selectTrack(i)
            }
        }
        if (trackMap.isEmpty()) error("track audio/video tidak ditemukan")
        if (rotation in listOf(90, 180, 270)) muxer.setOrientationHint(rotation)
        muxer.start()
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val firstSampleTimeUs = extractor.sampleTime.coerceAtLeast(0L)
        val maxInputSize = (0 until extractor.trackCount).mapNotNull { i ->
            try { extractor.getTrackFormat(i).getInteger(android.media.MediaFormat.KEY_MAX_INPUT_SIZE) } catch (_: Exception) { null }
        }.maxOrNull() ?: (8 * 1024 * 1024)
        val buffer = ByteBuffer.allocate(maxOf(8 * 1024 * 1024, maxInputSize))
        val info = android.media.MediaCodec.BufferInfo()
        var writtenSamples = 0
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
                writtenSamples++
            }
            if (!extractor.advance()) break
        }
        if (writtenSamples == 0) error("Tidak ada frame video/audio yang berhasil dipotong. Ekspor dibatalkan.")
        muxer.stop()
        if (!output.exists() || output.length() < 100_000L) error("Hasil ekspor terlalu kecil atau kosong (" + output.length() + " byte).")
    } catch (e: Exception) {
        output.delete()
        throw e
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
