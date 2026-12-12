package com.autoclip.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ClipProcessingService : Service() {
    companion object {
        const val ACTION_START = "com.autoclip.ai.action.START_CLIPPING"
        const val EXTRA_VIDEO_URI = "video_uri"
        const val EXTRA_API_KEY = "api_key"
        const val EXTRA_SUBTITLES = "subtitles_enabled"
        const val EXTRA_HOOK = "hook_enabled"
        const val EXTRA_HOOK_TEXT = "hook_text_enabled"
        const val EXTRA_SUBTITLE_STYLE = "subtitle_style"
        const val EXTRA_SOCIAL_TEXT = "social_text_enabled"
        const val EXTRA_OUTPUT_HEIGHT = "output_height"
        private const val CHANNEL_ID = "autoclip_processing"
        private const val NOTIFICATION_ID = 4107
        val processingState = mutableStateOf(false)
        val progressPercent = mutableIntStateOf(0)
        val progressMessage = mutableStateOf("Pilih video untuk memulai proses.")
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var manager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Proses AutoClip AI", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Status analisis dan pembuatan klip video"
                    setShowBadge(false)
                }
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_START) {
            processingState.value = false
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val uriText = intent.getStringExtra(EXTRA_VIDEO_URI)
        val apiKey = intent.getStringExtra(EXTRA_API_KEY)
        val subtitlesEnabled = intent.getBooleanExtra(EXTRA_SUBTITLES, true)
        val hookEnabled = intent.getBooleanExtra(EXTRA_HOOK, true)
        val hookTextEnabled = intent.getBooleanExtra(EXTRA_HOOK_TEXT, true)
        val subtitleStyle = intent.getIntExtra(EXTRA_SUBTITLE_STYLE, 0)
        val socialTextEnabled = intent.getBooleanExtra(EXTRA_SOCIAL_TEXT, true)
        val outputHeight = intent.getIntExtra(EXTRA_OUTPUT_HEIGHT, 1920).coerceIn(720, 1920)
        if (uriText.isNullOrBlank() || apiKey.isNullOrBlank()) {
            processingState.value = false
            stopSelf(startId)
            return START_NOT_STICKY
        }

        processingState.value = true
        progressPercent.intValue = 1
        progressMessage.value = "Menyiapkan pemrosesan video..."
        startForeground(NOTIFICATION_ID, buildNotification("Menyiapkan pemrosesan video...", true))
        serviceScope.launch {
            try {
                val results = analyzeAndExport(applicationContext, Uri.parse(uriText), apiKey, subtitlesEnabled, hookEnabled, hookTextEnabled, subtitleStyle, socialTextEnabled, outputHeight) { message ->
                    progressMessage.value = message
                    progressPercent.intValue = estimateProgress(message)
                    manager.notify(NOTIFICATION_ID, buildNotification(message + " (" + progressPercent.intValue + "%)", true))
                }
                val message = if (results.isEmpty()) {
                    "Proses selesai, tetapi tidak ada klip yang berhasil disimpan."
                } else {
                    "Selesai! ${results.size} klip tersimpan di Movies/AutoClip AI."
                }
                progressPercent.intValue = 100
                progressMessage.value = message
                manager.notify(NOTIFICATION_ID, buildNotification(message, false, true))
            } catch (error: Exception) {
                val message = error.message?.take(180) ?: "Terjadi kesalahan saat memproses video."
                progressMessage.value = "Gagal: $message"
                manager.notify(NOTIFICATION_ID, buildNotification("Gagal: $message", false, true))
            } finally {
                processingState.value = false
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun estimateProgress(message: String): Int {
        val upload = Regex("Upload bagian (\\d+)/(\\d+): (\\d+)%").find(message)
        if (upload != null) {
            val current = upload.groupValues[1].toIntOrNull() ?: 1
            val total = upload.groupValues[2].toIntOrNull() ?: 1
            val percent = upload.groupValues[3].toIntOrNull() ?: 0
            return (5 + ((current - 1) * 30 / total) + (percent * 30 / (100 * total))).coerceIn(5, 40)
        }
        val scan = Regex("bagian (\\d+)/(\\d+)").find(message)
        if (scan != null) {
            val current = scan.groupValues[1].toIntOrNull() ?: 1
            val total = scan.groupValues[2].toIntOrNull() ?: 1
            return (5 + 30 * current / total).coerceIn(5, 35)
        }
        if (message.contains("Memotong video bagian")) return 4
        if (message.contains("Menunggu Google memproses")) return 37
        if (message.contains("Google memproses video")) return 38
        if (message.contains("AI sedang memilih")) return 40
        val clip = Regex("Klip (\\d+)/(\\d+)").find(message) ?: Regex("Membuat klip (\\d+)/(\\d+)").find(message)
        if (clip != null) {
            val current = clip.groupValues[1].toIntOrNull() ?: 1
            val total = clip.groupValues[2].toIntOrNull() ?: 1
            val base = 40 + 55 * (current - 1) / total
            return when {
                message.contains("memotong") -> base.coerceIn(40, 94)
                message.contains("subtitle") -> (base + 12).coerceIn(40, 94)
                message.contains("render") -> (base + 22).coerceIn(40, 94)
                else -> base.coerceIn(40, 94)
            }
        }
        return 3
    }
    private fun buildNotification(message: String, ongoing: Boolean, completed: Boolean = false): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(if (completed) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_sys_upload)
            .setContentTitle("AutoClip AI")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openApp)
            .setOnlyAlertOnce(!completed)
            .setOngoing(ongoing)
            .setAutoCancel(completed)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(0, 0, ongoing)
            .build()
    }

    override fun onDestroy() {
        if (!processingState.value) progressMessage.value = "Proses terakhir selesai."
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
