package com.autoclip.ai

import android.content.ContentValues
import android.content.Intent
import android.app.Activity
import android.content.pm.PackageManager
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.VideoView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.json.JSONArray
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.io.File
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.PointF
import android.media.FaceDetector
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.graphics.Typeface
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import androidx.media3.effect.Crop
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ExportException
import kotlin.coroutines.suspendCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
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
    val serviceRunning by ClipProcessingService.processingState
    val liveProgress by ClipProcessingService.progressPercent
    val liveMessage by ClipProcessingService.progressMessage
    var exportedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var editorUri by remember { mutableStateOf<Uri?>(null) }
    var editorDuration by remember { mutableLongStateOf(0L) }
    var editorStart by remember { mutableFloatStateOf(0f) }
    var editorEnd by remember { mutableFloatStateOf(0f) }
    var editorDeleteConfirm by remember { mutableStateOf(false) }
    var editorBusy by remember { mutableStateOf(false) }
    var apiKey by remember { mutableStateOf(ApiKeyStore.load(context)) }
    var keySaved by remember { mutableStateOf(apiKey.isNotBlank()) }
    val settings = remember { context.getSharedPreferences("autoclip_settings", android.content.Context.MODE_PRIVATE) }
    var subtitlesEnabled by remember { mutableStateOf(settings.getBoolean("subtitles_enabled", true)) }
    var hookEnabled by remember { mutableStateOf(settings.getBoolean("hook_enabled", true)) }
    var hookTextEnabled by remember { mutableStateOf(settings.getBoolean("hook_text_enabled", true)) }
    var socialTextEnabled by remember { mutableStateOf(settings.getBoolean("social_text_enabled", true)) }
    var subtitleStyle by remember { mutableIntStateOf(settings.getInt("subtitle_style", 0)) }
    var outputHeight by remember { mutableIntStateOf(settings.getInt("output_height", 1920)) }
    fun saveOption(key: String, value: Any) {
        val editor = settings.edit()
        when (value) { is Boolean -> editor.putBoolean(key, value); is Int -> editor.putInt(key, value) }
        editor.apply()
    }

    val editorPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            editorUri = uri
            val meta = MediaMetadataRetriever()
            editorDuration = try { meta.setDataSource(context, uri); meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L }
                catch (_: Exception) { 0L } finally { try { meta.release() } catch (_: Exception) {} }
            editorStart = 0f
            editorEnd = editorDuration.toFloat()
            status = if (editorDuration > 0) "Klip siap diedit." else "Durasi klip tidak terbaca."
        }
    }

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
                        androidx.compose.foundation.Image(painter = painterResource(R.drawable.ic_autoclip_logo), contentDescription = "Logo AutoClip AI", modifier = Modifier.size(42.dp))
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
                    Text("VERSI 0.1.3 • BETA", color = Color(0xFF65D6B2),
                        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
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
                                try {
                                    ApiKeyStore.save(context, apiKey.trim())
                                    apiKey = apiKey.trim()
                                    keySaved = apiKey.isNotBlank()
                                    status = if (keySaved) "Gemini API key tersimpan terenkripsi." else "API key masih kosong."
                                } catch (error: Exception) {
                                    keySaved = false
                                    status = "Gagal mengamankan API key: " + (error.message ?: "kesalahan penyimpanan")
                                }
                            }, enabled = apiKey.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                                Text(if (keySaved) "API KEY TERSIMPAN" else "SIMPAN API KEY")
                            }
                            Text(if (keySaved) "API key tersimpan terenkripsi dengan Android Keystore." else "Tempel API key, lalu tekan Simpan API Key.", color = if (keySaved) Color(0xFF65D6B2) else Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                            Text("Video diunggah ke Google untuk dianalisis.", color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                item {
                    Surface(color = Color(0xFF1B1D2A), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("PENGATURAN AI & TEKS VIDEO", color = Color(0xFF9B8CFF), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Text("AI Hook Finder", color = Color.White, fontWeight = FontWeight.SemiBold); Text("Cari kalimat pembuka yang kuat dari isi klip.", color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall) }
                                Switch(checked = hookEnabled, onCheckedChange = { hookEnabled = it; saveOption("hook_enabled", it) })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Text("Tampilkan teks hook", color = Color.White, fontWeight = FontWeight.SemiBold); Text("Tempel hook di awal video selama 3 detik.", color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall) }
                                Switch(checked = hookTextEnabled, onCheckedChange = { hookTextEnabled = it; saveOption("hook_text_enabled", it) })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Text("Subtitle otomatis", color = Color.White, fontWeight = FontWeight.SemiBold); Text("Subtitle Bahasa Indonesia dengan waktu berurutan.", color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall) }
                                Switch(checked = subtitlesEnabled, onCheckedChange = { subtitlesEnabled = it; saveOption("subtitles_enabled", it) })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Text("Judul, caption & hashtag AI", color = Color.White, fontWeight = FontWeight.SemiBold); Text("Buat teks siap salin untuk TikTok/Reels di setiap klip.", color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall) }
                                Switch(checked = socialTextEnabled, onCheckedChange = { socialTextEnabled = it; saveOption("social_text_enabled", it) })
                            }
                            Text("GAYA SUBTITLE", color = Color(0xFFB8B9C8), style = MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = subtitleStyle == 0, onClick = { subtitleStyle = 0; saveOption("subtitle_style", 0) }, label = { Text("POP BOLD") })
                                FilterChip(selected = subtitleStyle == 1, onClick = { subtitleStyle = 1; saveOption("subtitle_style", 1) }, label = { Text("CLEAN") })
                            }
                            Text("RESOLUSI VIDEO", color = Color(0xFFB8B9C8), style = MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = outputHeight == 1280, onClick = { outputHeight = 1280; saveOption("output_height", 1280) }, label = { Text("720p • lebih ringan") })
                                FilterChip(selected = outputHeight == 1920, onClick = { outputHeight = 1920; saveOption("output_height", 1920) }, label = { Text("1080p • tajam") })
                            }
                            Text("Pengaturan tersimpan otomatis.", color = Color(0xFF65D6B2), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                item {
                    Text("PENGATURAN OUTPUT", color = Color(0xFF9B8CFF),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoTile("Format", "MP4")
                        InfoTile("Deteksi", "Gemini AI")
                        InfoTile("Durasi target", "40 dtk")
                    }
                }
                item {
                    Button(
                        onClick = {
                            val source = videoUri ?: return@Button
                            if (apiKey.isBlank()) { status = "Masukkan Gemini API key terlebih dahulu."; return@Button }
                            ClipProcessingService.processingState.value = true
                            status = "Proses berjalan di latar belakang. Pantau notifikasi AutoClip AI."
                            if (Build.VERSION.SDK_INT >= 33 &&
                                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                (context as? Activity)?.requestPermissions(
                                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2401
                                )
                            }
                            val serviceIntent = Intent(context, ClipProcessingService::class.java).apply {
                                action = ClipProcessingService.ACTION_START
                                putExtra(ClipProcessingService.EXTRA_VIDEO_URI, source.toString())
                                putExtra(ClipProcessingService.EXTRA_API_KEY, apiKey.trim())
                                putExtra(ClipProcessingService.EXTRA_SUBTITLES, subtitlesEnabled)
                                putExtra(ClipProcessingService.EXTRA_HOOK, hookEnabled)
                                putExtra(ClipProcessingService.EXTRA_HOOK_TEXT, hookTextEnabled)
                                putExtra(ClipProcessingService.EXTRA_SUBTITLE_STYLE, subtitleStyle)
                                putExtra(ClipProcessingService.EXTRA_SOCIAL_TEXT, socialTextEnabled)
                                putExtra(ClipProcessingService.EXTRA_OUTPUT_HEIGHT, outputHeight)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(serviceIntent)
                            else context.startService(serviceIntent)
                        },
                        enabled = videoUri != null && !serviceRunning,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (serviceRunning) "SEDANG MEMPROSES..." else "DETEKSI & EKSPOR KLIP")
                    }
                }
                item {
                    Surface(color = Color(0xFF1B1D2A), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("MONITOR PROSES", color = Color(0xFF9B8CFF), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                Surface(color = if (serviceRunning) Color(0xFF173C34) else Color(0xFF303243), shape = RoundedCornerShape(50)) {
                                    Text(if (serviceRunning) "BERJALAN" else "SIAP", modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = if (serviceRunning) Color(0xFF65D6B2) else Color(0xFFB8B9C8), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("$liveProgress%", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                Text(if (serviceRunning) "progres perkiraan tahap" else "progres sesi terakhir", color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                            }
                            LinearProgressIndicator(progress = { liveProgress.coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxWidth().height(8.dp), color = Color(0xFF65D6B2), trackColor = Color(0xFF353748))
                            Text(liveMessage, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                            Text("Monitor diperbarui otomatis saat tahap proses berubah.", color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                item {
                    Surface(color = Color(0xFF1B1D2A), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("EDITOR KLIP", color = Color(0xFF9B8CFF), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text("Preview klip, potong bagian awal/akhir, atau hapus file dari galeri.", color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { editorPicker.launch(arrayOf("video/*")) }, modifier = Modifier.fillMaxWidth()) { Text(if (editorUri == null) "PILIH KLIP UNTUK DIEDIT" else "GANTI KLIP") }
                            if (editorUri != null && editorDuration > 1000L) {
                                AndroidView(factory = { ctx -> VideoView(ctx).apply { setVideoURI(editorUri); setOnPreparedListener { player -> player.isLooping = true; this.start() } } },
                                    update = { view -> if (view.tag != editorUri.toString()) { view.tag = editorUri.toString(); view.setVideoURI(editorUri); view.setOnPreparedListener { player -> player.isLooping = true; view.start() } } },
                                    modifier = Modifier.fillMaxWidth().height(210.dp))
                                Text("Mulai: ${formatDuration(editorStart.toLong())}", color = Color.White)
                                Slider(value = editorStart, onValueChange = { editorStart = it.coerceAtMost(editorEnd - 1000f) }, valueRange = 0f..(editorDuration - 1000L).toFloat())
                                Text("Akhir: ${formatDuration(editorEnd.toLong())}", color = Color.White)
                                Slider(value = editorEnd, onValueChange = { editorEnd = it.coerceAtLeast(editorStart + 1000f) }, valueRange = 1000f..editorDuration.toFloat())
                                Text("Durasi hasil: ${formatDuration((editorEnd - editorStart).toLong())}", color = Color(0xFF65D6B2), fontWeight = FontWeight.Bold)
                                Button(onClick = {
                                    val source = editorUri ?: return@Button
                                    editorBusy = true
                                    status = "Menyimpan hasil potongan..."
                                    scope.launch {
                                        try {
                                            val resultUri = withContext(Dispatchers.IO) {
                                                val meta = MediaMetadataRetriever()
                                                meta.setDataSource(context, source)
                                                val rotation = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                                                meta.release()
                                                val temp = File(context.cacheDir, "editor_${System.currentTimeMillis()}.mp4")
                                                trimMp4(context, source, temp, (editorStart * 1000f).toLong(), (editorEnd * 1000f).toLong(), rotation)
                                                try {
                                                    val values = ContentValues().apply {
                                                        put(MediaStore.Video.Media.DISPLAY_NAME, "AutoClip_Edit_${System.currentTimeMillis()}.mp4")
                                                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                                                        if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/AutoClip AI")
                                                    }
                                                    val dest = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: error("Tidak bisa membuat file hasil.")
                                                    try { context.contentResolver.openOutputStream(dest)?.use { stream -> temp.inputStream().use { it.copyTo(stream) } } ?: error("Gagal menyimpan hasil."); dest }
                                                    catch (e: Exception) { context.contentResolver.delete(dest, null, null); throw e }
                                                } finally { temp.delete() }
                                            }
                                            editorUri = resultUri
                                            val meta = MediaMetadataRetriever()
                                            editorDuration = try { meta.setDataSource(context, resultUri); meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L } finally { meta.release() }
                                            editorStart = 0f; editorEnd = editorDuration.toFloat()
                                            status = "Hasil edit tersimpan di Movies/AutoClip AI."
                                        } catch (e: Exception) { status = "Edit gagal: ${e.message}" }
                                        finally { editorBusy = false }
                                    }
                                }, enabled = !editorBusy && editorEnd - editorStart >= 1000f, modifier = Modifier.fillMaxWidth()) { Text(if (editorBusy) "MENYIMPAN..." else "SIMPAN HASIL POTONG") }
                                OutlinedButton(onClick = { editorDeleteConfirm = true }, enabled = !editorBusy, modifier = Modifier.fillMaxWidth()) { Text("HAPUS KLIP INI") }
                            }
                        }
                    }
                }
                if (editorDeleteConfirm) {
                    item {
                        AlertDialog(onDismissRequest = { editorDeleteConfirm = false }, title = { Text("Hapus klip?") },
                            text = { Text("File yang dipilih akan dihapus dari galeri. Tindakan ini tidak bisa dibatalkan.") },
                            confirmButton = { TextButton(onClick = {
                                editorUri?.let { uri -> try { context.contentResolver.delete(uri, null, null); editorUri = null; editorDuration = 0L; status = "Klip dihapus dari galeri." } catch (e: Exception) { status = "Gagal menghapus: ${e.message}" } }
                                editorDeleteConfirm = false
                            }) { Text("HAPUS") } },
                            dismissButton = { TextButton(onClick = { editorDeleteConfirm = false }) { Text("BATAL") } })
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
                            Text("Beta 0.5: AI memilih hingga 10 momen, membuat subtitle Bahasa Indonesia, dan mengekspor video vertikal 9:16.",
                                color = Color(0xFFB8B9C8), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private data class ClipRange(val startSeconds: Long, val durationSeconds: Long, val reason: String, val score: Int = 0)

suspend fun analyzeAndExport(context: android.content.Context, uri: Uri, apiKey: String, subtitlesEnabled: Boolean = true, hookEnabled: Boolean = true, hookTextEnabled: Boolean = true, subtitleStyle: Int = 0, socialTextEnabled: Boolean = true, outputHeight: Int = 1920, onProgress: (String) -> Unit = {}): List<Uri> {
    val clips = analyzeVideoWithGemini(context, uri, apiKey, onProgress)
    if (clips.isEmpty()) error("AI tidak menemukan momen yang layak dijadikan klip.")
    onProgress("AI memilih ${clips.size} klip terbaik. Skor: ${clips.joinToString(", ") { it.score.toString() }}")
    val saved = mutableListOf<Uri>()
    val retriever = MediaMetadataRetriever()
    retriever.setDataSource(context, uri)
    val totalUs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000L
    val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
    retriever.release()
    if (totalUs <= 0L) error("durasi video tidak terbaca")
    for ((index, clip) in clips.withIndex()) {
        onProgress("Membuat klip ${index + 1}/${clips.size}: memotong video...")
        val startUs = (clip.startSeconds * 1_000_000L).coerceIn(0L, totalUs - 1L)
        val endUs = minOf(totalUs, startUs + clip.durationSeconds * 1_000_000L)
        if (endUs <= startUs) continue
        val temp = File(context.cacheDir, "autoclip_${System.currentTimeMillis()}_$index.mp4")
        val rendered = File(context.cacheDir, "autoclip_render_${System.currentTimeMillis()}_$index.mp4")
        try {
            trimMp4(context, uri, temp, startUs, endUs, rotation)
            val actualClipDurationSeconds = run {
                val clipMeta = MediaMetadataRetriever()
                try {
                    clipMeta.setDataSource(temp.absolutePath)
                    ((clipMeta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000.0)
                        .coerceAtLeast(0.0)
                } finally { clipMeta.release() }
            }
            val captions = if (subtitlesEnabled || hookEnabled || socialTextEnabled) {
                onProgress("Klip ${index + 1}/${clips.size}: membaca ucapan untuk subtitle dan hook...")
                transcribeClipWithGemini(temp, apiKey, actualClipDurationSeconds)
            } else emptyList()
            var hook: String? = null
            if (hookEnabled || socialTextEnabled) {
                onProgress("Klip ${index + 1}/${clips.size}: membuat hook dan metadata dalam satu permintaan AI...")
                try {
                    val extras = createClipExtrasWithGemini(apiKey, captions, clip.reason, hookEnabled, socialTextEnabled)
                    hook = extras.optString("hook").takeIf { it.isNotBlank() && it != "null" }
                    if (socialTextEnabled) saveSocialMetadata(context, index + 1, extras)
                } catch (_: Exception) {
                    onProgress("Klip ${index + 1}: hook/metadata gagal dibuat; ekspor video tetap dilanjutkan.")
                }
            }
            onProgress("Klip ${index + 1}/${clips.size}: render vertikal 9:16...")
            renderVerticalWithCaptions(context, temp, rendered, if (subtitlesEnabled) captions else emptyList(), if (hookTextEnabled) hook else null, subtitleStyle, outputHeight)
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "AutoClip_${index + 1}_${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/AutoClip AI")
            }
            val outputUri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("tidak bisa membuat file klip ${index + 1} di galeri")
            try {
                context.contentResolver.openOutputStream(outputUri)?.use { out -> rendered.inputStream().use { it.copyTo(out) } }
                    ?: error("tidak bisa menyimpan klip ${index + 1}")
                saved.add(outputUri)
            } catch (e: Exception) {
                context.contentResolver.delete(outputUri, null, null)
                throw e
            }
        } finally { temp.delete(); rendered.delete() }
    }
    return saved
}

private fun analyzeVideoWithGemini(context: android.content.Context, uri: Uri, apiKey: String, onProgress: (String) -> Unit = {}): List<ClipRange> {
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
        val part = chunkIndex + 1
        val chunk = File(context.cacheDir, "autoclip_scan_${System.currentTimeMillis()}_$chunkIndex.mp4")
        try {
            onProgress("Memotong video bagian $part/$chunkCount...")
            trimMp4(context, uri, chunk, offset * 1_000_000L, (offset + length) * 1_000_000L, rotation)
            onProgress("Potongan $part/$chunkCount siap (${chunk.length() / (1024 * 1024)} MB). Menyiapkan upload...")
            allClips.addAll(uploadAndAnalyzeGeminiChunk(chunk, apiKey, offset, length, part, chunkCount, onProgress))
        } finally { chunk.delete() }
    }
    val selected = mutableListOf<ClipRange>()
    for (clip in allClips.distinctBy { it.startSeconds to it.durationSeconds }.sortedByDescending { it.score }) {
        val overlaps = selected.any {
            clip.startSeconds < it.startSeconds + it.durationSeconds &&
                it.startSeconds < clip.startSeconds + clip.durationSeconds
        }
        if (!overlaps && clip.score >= 35) selected.add(clip)
        if (selected.size == 10) break
    }
    return selected.sortedBy { it.startSeconds }
}

private fun uploadAndAnalyzeGeminiChunk(local: File, apiKey: String, offsetSeconds: Long, durationSeconds: Long, part: Int, totalParts: Int, onProgress: (String) -> Unit): List<ClipRange> {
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
    onProgress("Upload bagian $part/$totalParts: 0% (0/${local.length() / (1024 * 1024)} MB)...")
    var uploaded = 0L
    var lastReported = -1
    local.inputStream().use { input ->
        upload.outputStream.use { output ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
                uploaded += count
                val percent = (uploaded * 100L / local.length()).toInt().coerceIn(0, 100)
                if (percent >= lastReported + 5 || percent == 100) {
                    lastReported = percent
                    onProgress("Upload bagian $part/$totalParts: $percent% (${uploaded / (1024 * 1024)}/${local.length() / (1024 * 1024)} MB)")
                }
            }
            output.flush()
        }
    }
    onProgress("Upload bagian $part/$totalParts selesai. Menunggu Google memproses video...")
    val upCode = upload.responseCode
    val upBody = (if (upCode in 200..299) upload.inputStream else upload.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
    upload.disconnect()
    if (upCode !in 200..299) error("Upload video gagal: $upBody")
    val file = JSONObject(upBody).optJSONObject("file") ?: JSONObject(upBody)
    val name = file.optString("name")
    val fileUri = file.optString("uri")
    val mime = file.optString("mimeType", "video/mp4")
    if (name.isBlank() || fileUri.isBlank()) error("Respons upload Gemini tidak lengkap")
    try {
    var ready = false
    for (i in 0 until 48) {
        onProgress("Google memproses video bagian $part/$totalParts (pemeriksaan ${i + 1}/48)...")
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
    onProgress("AI sedang memilih momen terbaik dari bagian $part/$totalParts...")
    val prompt = """Analisis video sumber berdurasi $durationSeconds detik untuk TikTok/Reels/Shorts Indonesia. Temukan 5 sampai 7 kandidat momen TERBAIK yang benar-benar berbeda, target sekitar 40 detik per klip (ideal 38-42 detik). Pilih momen dengan konteks utuh; sistem akan menormalkan rentang menjadi 40 detik. Jangan berhenti setelah menemukan 2 atau 3. Cari momen tersebar sepanjang potongan video, bukan hanya di awal. Prioritaskan hook kuat dalam 3 detik pertama, emosi/reaksi nyata, cerita dengan payoff, tips praktis, opini tajam, atau informasi mengejutkan. Nilai tiap kandidat 1-100 berdasarkan daya tarik, kejelasan konteks, potensi ditonton sampai selesai, dan bisa dipahami tanpa bagian sebelumnya. Hindari jeda, intro/outro, bagian kosong, pengulangan, kalimat terpotong, dan momen yang saling tumpang tindih. Setiap kandidat harus punya awal dan akhir yang utuh. Waktu relatif terhadap awal potongan ini (0 sampai $durationSeconds). Jangan mengarang kejadian atau menaikkan skor tanpa alasan. Jika potongan memang tidak punya cukup momen, berikan kandidat valid sebanyak yang tersedia. Kembalikan HANYA JSON valid: {"clips":[{"start_seconds":12,"duration_seconds":28,"score":92,"reason":"hook kuat dan tips praktis"}]}"""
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
    logGeminiUsage(aiBody, "video_chunk_analysis")
    val candidates = JSONObject(aiBody).optJSONArray("candidates") ?: error("Gemini tidak memberi hasil")
    val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: error("Hasil AI kosong")
    val answer = (0 until parts.length()).joinToString("") { parts.optJSONObject(it)?.optString("text").orEmpty() }
    val json = Regex("\\{[\\s\\S]*\\}").find(answer)?.value ?: error("Format jawaban AI tidak dikenali: $answer")
    val array = JSONObject(json).optJSONArray("clips") ?: error("AI tidak mengembalikan daftar klip.")
    val result = mutableListOf<ClipRange>()
    for (i in 0 until array.length()) {
        val item = array.optJSONObject(i) ?: continue
        val start = item.optDouble("start_seconds", Double.NaN)
        val duration = item.optDouble("duration_seconds", Double.NaN)
        if (!start.isFinite() || !duration.isFinite() || start < 0 || duration < 8) continue
        // Normalize each selected moment to 40 seconds while keeping it near the center.
        // If the source chunk itself is shorter than 40 seconds, use the available duration.
        val targetDuration = minOf(40L, durationSeconds)
        if (targetDuration <= 0L) continue
        val safeStartMax = (durationSeconds - targetDuration).coerceAtLeast(0L)
        val candidateCenter = start + (duration.coerceIn(8.0, 90.0) / 2.0)
        val normalizedStart = (candidateCenter - targetDuration / 2.0).toLong().coerceIn(0L, safeStartMax)
        result.add(ClipRange(offsetSeconds + normalizedStart, targetDuration, item.optString("reason"), item.optInt("score", 50).coerceIn(1, 100)))
    }
    return result
    } finally {
        deleteGeminiFile(name, apiKey)
    }
}


private fun deleteGeminiFile(name: String, apiKey: String) {
    if (name.isBlank()) return
    var connection: HttpURLConnection? = null
    try {
        connection = (URL("https://generativelanguage.googleapis.com/v1beta/$name?key=$apiKey").openConnection() as HttpURLConnection).apply {
            requestMethod = "DELETE"
            connectTimeout = 10000
            readTimeout = 15000
        }
        val code = connection.responseCode
        if (code !in 200..299 && code != 404) {
            val message = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            android.util.Log.w("AutoClipAI", "Gemini temporary file cleanup failed ($code): $message")
        }
    } catch (error: Exception) {
        android.util.Log.w("AutoClipAI", "Gemini temporary file cleanup failed", error)
    } finally {
        connection?.disconnect()
    }
}


/**
 * Log only Gemini token counters. Never log prompts, transcripts, video data, or API keys.
 */
private fun logGeminiUsage(responseBody: String, operation: String) {
    try {
        val usage = JSONObject(responseBody).optJSONObject("usageMetadata") ?: return
        val promptTokens = usage.optInt("promptTokenCount", -1)
        val candidateTokens = usage.optInt("candidatesTokenCount", -1)
        val totalTokens = usage.optInt("totalTokenCount", -1)
        android.util.Log.i(
            "AutoClipAI_Tokens",
            "operation=$operation prompt=$promptTokens candidates=$candidateTokens total=$totalTokens"
        )
    } catch (error: Exception) {
        android.util.Log.w("AutoClipAI_Tokens", "Unable to parse Gemini usage metadata", error)
    }
}

private data class CaptionRange(val startSeconds: Double, val endSeconds: Double, val text: String)

private fun transcribeClipWithGemini(local: File, apiKey: String, clipDurationSeconds: Double): List<CaptionRange> {
    val init = (URL("https://generativelanguage.googleapis.com/upload/v1beta/files?key=$apiKey").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 30000; readTimeout = 30000; doOutput = true
        setRequestProperty("X-Goog-Upload-Protocol", "resumable")
        setRequestProperty("X-Goog-Upload-Command", "start")
        setRequestProperty("X-Goog-Upload-Header-Content-Length", local.length().toString())
        setRequestProperty("X-Goog-Upload-Header-Content-Type", "video/mp4")
        setRequestProperty("Content-Type", "application/json")
    }
    init.outputStream.use { it.write(JSONObject().put("file", JSONObject().put("display_name", "caption_${local.name}")).toString().toByteArray(Charsets.UTF_8)) }
    val initCode = init.responseCode
    if (initCode !in 200..299) {
        val msg = init.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $initCode"
        init.disconnect(); error("Upload subtitle gagal: $msg")
    }
    val uploadUrl = init.getHeaderField("X-Goog-Upload-URL") ?: error("URL upload subtitle tidak ditemukan")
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
    if (upCode !in 200..299) error("Upload untuk subtitle gagal: $upBody")
    val file = JSONObject(upBody).optJSONObject("file") ?: JSONObject(upBody)
    val name = file.optString("name")
    val fileUri = file.optString("uri")
    if (name.isBlank() || fileUri.isBlank()) error("File subtitle tidak terbaca")
    try {
    var ready = false
    for (i in 0 until 36) {
        val check = URL("https://generativelanguage.googleapis.com/v1beta/$name?key=$apiKey").openConnection() as HttpURLConnection
        check.connectTimeout = 20000; check.readTimeout = 20000
        val code = check.responseCode
        val body = (if (code in 200..299) check.inputStream else check.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        check.disconnect()
        if (code !in 200..299) error("Cek file subtitle gagal: $body")
        when (JSONObject(body).optString("state")) {
            "ACTIVE" -> { ready = true; break }
            "FAILED" -> error("Google gagal membaca audio klip")
        }
        Thread.sleep(4000)
    }
    if (!ready) error("Proses subtitle terlalu lama")
    val prompt = """Dengarkan ucapan dalam video ini dan buat subtitle Bahasa Indonesia yang akurat. Jangan menerjemahkan jika pembicara memakai bahasa Indonesia. Pecah menjadi potongan pendek 2-7 kata yang mudah dibaca. Sertakan waktu mulai dan selesai dalam DETIK relatif terhadap awal klip (0 sampai ${"%.2f".format(java.util.Locale.US, clipDurationSeconds)}). Setiap subtitle hanya 2-7 kata, idealnya tampil 0,5-3 detik dan harus mengikuti waktu ucapan dengan akurat. Jangan menebak kata yang tidak terdengar. Abaikan musik dan efek suara. Jika tidak ada ucapan, kembalikan array kosong. Kembalikan HANYA JSON valid: {"captions":[{"start_seconds":0.4,"end_seconds":1.8,"text":"Halo semuanya"}]}"""
    val req = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray()
        .put(JSONObject().put("text", prompt))
        .put(JSONObject().put("file_data", JSONObject().put("mime_type", "video/mp4").put("file_uri", fileUri))))))
    val ai = (URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 30000; readTimeout = 180000; doOutput = true
        setRequestProperty("Content-Type", "application/json")
    }
    ai.outputStream.use { it.write(req.toString().toByteArray(Charsets.UTF_8)) }
    val code = ai.responseCode
    val body = (if (code in 200..299) ai.inputStream else ai.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
    ai.disconnect()
    if (code !in 200..299) error("Gemini subtitle error: $body")
    logGeminiUsage(body, "clip_transcription")
    val parts = JSONObject(body).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
        ?: error("Gemini tidak mengembalikan subtitle")
    val answer = (0 until parts.length()).joinToString("") { parts.optJSONObject(it)?.optString("text").orEmpty() }
    val json = Regex("\\{[\\s\\S]*\\}").find(answer)?.value ?: error("Format subtitle tidak dikenali")
    val array = JSONObject(json).optJSONArray("captions") ?: JSONArray()
    val captions = mutableListOf<CaptionRange>()
    for (i in 0 until array.length()) {
        val item = array.optJSONObject(i) ?: continue
        val start = item.optDouble("start_seconds", Double.NaN)
        val end = item.optDouble("end_seconds", Double.NaN)
        val text = item.optString("text").trim()
        if (start.isFinite() && end.isFinite() && start >= 0 && end > start && text.isNotBlank() && clipDurationSeconds > 0.0) {
            val safeStart = start.coerceIn(0.0, clipDurationSeconds)
            val safeEnd = end.coerceIn(0.0, clipDurationSeconds)
            if (safeEnd - safeStart >= 0.20) {
                captions.add(CaptionRange(safeStart, minOf(safeEnd, safeStart + 3.5), text))
            }
        }
    }
    // Rapikan hasil Gemini: buang duplikat dan potong rentang yang saling tumpang tindih.
    val sorted = captions
        .filter { it.endSeconds > it.startSeconds }
        .sortedWith(compareBy<CaptionRange> { it.startSeconds }.thenBy { it.endSeconds })
    val unique = mutableListOf<CaptionRange>()
    for (item in sorted) {
        val normalizedText = item.text.replace(Regex("\\s+"), " ").trim()
        if (normalizedText.isBlank()) continue
        val previous = unique.lastOrNull()
        if (previous != null && previous.text.equals(normalizedText, ignoreCase = true) &&
            item.startSeconds <= previous.endSeconds + 0.20) {
            unique[unique.lastIndex] = previous.copy(endSeconds = maxOf(previous.endSeconds, item.endSeconds))
        } else {
            unique.add(item.copy(text = normalizedText))
        }
    }
    // Trim the earlier caption at the next caption's start; never shift a late caption forward.
    val nonOverlapping = mutableListOf<CaptionRange>()
    for (index in unique.indices) {
        val item = unique[index]
        val nextStart = unique.getOrNull(index + 1)?.startSeconds
        val safeEnd = minOf(item.endSeconds, nextStart?.minus(0.04) ?: item.endSeconds)
        if (safeEnd - item.startSeconds < 0.20) continue
        nonOverlapping.add(item.copy(endSeconds = safeEnd))
    }
    return nonOverlapping
    } finally {
        deleteGeminiFile(name, apiKey)
    }
}

@OptIn(UnstableApi::class)
private class TimedCaptionOverlay(private val captions: List<CaptionRange>, private val style: Int = 0) : CanvasOverlay(true) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.create(if (this@TimedCaptionOverlay.style == 0) "sans-serif-black" else "sans-serif-medium", Typeface.BOLD) }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-black", Typeface.BOLD); style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeWidth = 7f }
    private val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (this@TimedCaptionOverlay.style == 0) 0xDD17132F.toInt() else 0x99000000.toInt() }
    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        val sec = presentationTimeUs / 1_000_000.0
        val caption = captions
            .filter { sec >= it.startSeconds && sec < it.endSeconds }
            .maxByOrNull { it.startSeconds } ?: return
        var size = canvas.height * 0.038f
        fill.textSize = size; stroke.textSize = size
        val maxWidth = canvas.width * 0.88f
        val words = caption.text.split(Regex("\\s+"))
        fun makeLines(): MutableList<String> {
            val result = mutableListOf<String>()
            var line = ""
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (fill.measureText(candidate) > maxWidth && line.isNotEmpty()) {
                    result.add(line)
                    line = word
                } else line = candidate
            }
            if (line.isNotEmpty()) result.add(line)
            return result
        }
        var lines = makeLines()
        while (lines.size > 2 && size > canvas.height * 0.027f) {
            size *= 0.9f
            fill.textSize = size; stroke.textSize = size
            lines = makeLines()
        }
        if (lines.size > 2) {
            lines[1] = lines.drop(1).joinToString(" ").let { text ->
                var shortened = text
                while (shortened.isNotEmpty() && fill.measureText("$shortened…") > maxWidth) {
                    shortened = shortened.dropLast(1)
                }
                "$shortened…"
            }
            while (lines.size > 2) lines.removeAt(2)
        }
        val lineHeight = size * 1.18f
        val centerY = canvas.height * 0.80f
        val top = centerY - (lines.size * lineHeight) / 2f - size * 0.35f
        val bottom = centerY + (lines.size * lineHeight) / 2f + size * 0.35f
        canvas.drawRoundRect(RectF(canvas.width * 0.06f, top, canvas.width * 0.94f, bottom), 18f, 18f, panel)
        lines.forEachIndexed { index, value ->
            val y = centerY + (index - (lines.size - 1) / 2f) * lineHeight
            canvas.drawText(value, canvas.width / 2f, y, stroke)
            canvas.drawText(value, canvas.width / 2f, y, fill)
        }
    }
}



private fun saveSocialMetadata(context: android.content.Context, index: Int, data: JSONObject) {
    val title = data.optString("title", "Klip menarik").take(100)
    val caption = data.optString("caption", "").take(500)
    val tags = data.optJSONArray("hashtags") ?: JSONArray()
    val hashtags = (0 until tags.length())
        .map { tags.optString(it).trim() }
        .filter { it.startsWith("#") }
        .take(10)
    val content = "JUDUL\n$title\n\nCAPTION\n$caption\n\nHASHTAG\n${hashtags.joinToString(" ")}\n"
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, "AutoClip_${index}_caption.txt")
        put(MediaStore.Downloads.MIME_TYPE, "text/plain")
        if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Downloads.RELATIVE_PATH, "Download/AutoClip AI")
    }
    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: error("Tidak bisa membuat file caption")
    try {
        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(content) }
            ?: error("Tidak bisa menyimpan caption")
    } catch (e: Exception) {
        context.contentResolver.delete(uri, null, null)
        throw e
    }
}


private fun createClipExtrasWithGemini(
    apiKey: String,
    captions: List<CaptionRange>,
    reason: String,
    includeHook: Boolean,
    includeSocial: Boolean
): JSONObject {
    val transcript = captions.joinToString(" ") { it.text }.take(5000)
    val prompt = """Buat keluaran untuk klip video pendek berbahasa Indonesia. Jangan mengarang fakta.
Alasan momen: $reason
Transkrip: $transcript
Kebutuhan:
- hook: ${if (includeHook) "buat satu kalimat hook maksimal 8 kata, spesifik, menarik, bukan clickbait palsu." else "isi string kosong."}
- metadata: ${if (includeSocial) "buat judul spesifik, caption natural 1-2 kalimat, dan 5-8 hashtag relevan." else "isi title dan caption dengan string kosong serta hashtags dengan array kosong."}
Kembalikan HANYA JSON valid dengan bentuk: {"hook":"","title":"","caption":"","hashtags":[]}"""
    val request = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
    val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 20000; readTimeout = 60000; doOutput = true
        setRequestProperty("Content-Type", "application/json")
    }
    try {
        conn.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val response = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) error("Hook/metadata AI HTTP $code: $response")
        logGeminiUsage(response, "hook_and_social_metadata")
        val parts = JSONObject(response).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: error("Hook/metadata AI kosong")
        val answer = (0 until parts.length()).joinToString("") { parts.optJSONObject(it)?.optString("text").orEmpty() }
        val json = Regex("\\{[\\s\\S]*\\}").find(answer)?.value ?: error("Format hook/metadata tidak valid")
        return JSONObject(json)
    } finally {
        conn.disconnect()
    }
}

@OptIn(UnstableApi::class)
private class TimedHookOverlay(private val hook: String) : CanvasOverlay(true) {
    private val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xEE6C4DFF.toInt() }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE; textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
    }
    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        if (presentationTimeUs > 3_000_000L) return
        val size = canvas.height * 0.052f
        text.textSize = size
        val maxWidth = canvas.width * 0.84f
        val lines = mutableListOf<String>()
        var line = ""
        for (word in hook.split(Regex("\\s+"))) {
            val candidate = if (line.isEmpty()) word else line + " " + word
            if (text.measureText(candidate) > maxWidth && line.isNotEmpty()) { lines.add(line); line = word }
            else line = candidate
        }
        if (line.isNotBlank()) lines.add(line)
        val shown = lines.take(2)
        val lineHeight = size * 1.18f
        val centerY = canvas.height * 0.20f
        val pad = size * 0.55f
        val top = centerY - shown.size * lineHeight / 2f - pad
        val bottom = centerY + shown.size * lineHeight / 2f + pad
        canvas.drawRoundRect(RectF(canvas.width * 0.07f, top, canvas.width * 0.93f, bottom), 24f, 24f, background)
        shown.forEachIndexed { i, value -> canvas.drawText(value, canvas.width / 2f, centerY + (i - (shown.size - 1) / 2f) * lineHeight, text) }
    }
}

private fun detectFaceCenter(retriever: MediaMetadataRetriever, width: Int, height: Int, durationMs: Long): PointF? {
    if (width < 2 || height < 2) return null
    val timeUs = (durationMs.coerceAtLeast(1000L) / 2L) * 1000L
    val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
    val rgb = try { frame.copy(Bitmap.Config.RGB_565, false) } finally { frame.recycle() }
    return try {
        val detector = FaceDetector(rgb.width, rgb.height, 5)
        val faces = arrayOfNulls<FaceDetector.Face>(5)
        val count = detector.findFaces(rgb, faces)
        if (count <= 0) null else {
            val midpoint = PointF()
            faces.filterNotNull().take(count).maxByOrNull { it.confidence() }?.getMidPoint(midpoint)
            val face = faces.filterNotNull().take(count).maxByOrNull { it.confidence() }
            if (face == null) null else {
                face.getMidPoint(midpoint)
                PointF((midpoint.x / rgb.width * 2f - 1f).coerceIn(-1f, 1f),
                    (midpoint.y / rgb.height * 2f - 1f).coerceIn(-1f, 1f))
            }
        }
    } finally { rgb.recycle() }
}

@OptIn(UnstableApi::class)
private suspend fun renderVerticalWithCaptions(context: android.content.Context, input: File, output: File, captions: List<CaptionRange>, hookText: String? = null, subtitleStyle: Int = 0, outputHeight: Int = 1920) {
    val meta = MediaMetadataRetriever()
    meta.setDataSource(input.absolutePath)
    val width = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
    val height = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
    val durationMs = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    val faceCenter = try { detectFaceCenter(meta, width, height, durationMs) } catch (_: Exception) { null }
    meta.release()
    if (width <= 0 || height <= 0) error("Resolusi video tidak terbaca untuk crop 9:16")
    val aspect = width.toFloat() / height.toFloat()
    val target = 9f / 16f
    val crop = if (aspect > target) {
        val half = target / aspect
        val center = (faceCenter?.x ?: 0f).coerceIn(-1f + half, 1f - half)
        Crop(center - half, center + half, -1f, 1f)
    } else {
        val half = aspect / target
        val center = (faceCenter?.y ?: 0f).coerceIn(-1f + half, 1f - half)
        Crop(-1f, 1f, center - half, center + half)
    }
    val videoEffects = mutableListOf<androidx.media3.common.Effect>(crop, Presentation.createForHeight(outputHeight.coerceIn(720, 1920)))
    val overlays = mutableListOf<androidx.media3.effect.TextureOverlay>()
    if (captions.isNotEmpty()) overlays.add(TimedCaptionOverlay(captions, subtitleStyle))
    if (!hookText.isNullOrBlank()) overlays.add(TimedHookOverlay(hookText))
    if (overlays.isNotEmpty()) videoEffects.add(OverlayEffect(overlays))
    val edited = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(input)))
        .setEffects(Effects(emptyList(), videoEffects))
        .build()
    withContext(Dispatchers.Main) {
        suspendCoroutine<Unit> { continuation ->
            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (continuation.context[Job]?.isActive == true) continuation.resume(Unit)
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    if (continuation.context[Job]?.isActive == true) continuation.resumeWithException(exportException)
                }
            }
            try {
                val transformer = Transformer.Builder(context).addListener(listener).build()
                transformer.start(edited, output.absolutePath)
            } catch (e: Exception) { continuation.resumeWithException(e) }
        }
    }
    if (!output.exists() || output.length() < 100_000L) error("Hasil render vertikal kosong atau terlalu kecil")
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
