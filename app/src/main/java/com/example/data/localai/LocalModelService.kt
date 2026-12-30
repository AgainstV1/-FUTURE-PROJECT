package com.example.data.localai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.KelvinDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service that runs a downloaded local model in the background.
 *
 * Started on demand — when the user picks a downloaded model, taps "Run on device",
 * or sends a message to a local model — it loads the weights through the runtime
 * that supports the file's format and serves them on 127.0.0.1 (OpenAI-compatible).
 * Stop it from the notification or from the Models screen.
 */
class LocalModelService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        wakeLock = (getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kelvin:local-model")
            ?.apply {
                setReferenceCounted(false)
                runCatching { acquire() }
            }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch {
                    LocalModelEngine.unload()
                    ServiceCompat.stopForeground(this@LocalModelService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            else -> {
                val modelKey = intent?.getStringExtra(EXTRA_MODEL_KEY).orEmpty()
                if (modelKey.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                goForeground("Kelvin local model", "Loading local model…")
                serviceScope.launch { runLoad(modelKey) }
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        runCatching { wakeLock?.release() }
        wakeLock = null
        serviceScope.cancel()
        // Keep a load failure visible so the chat can show the real reason.
        if (LocalModelEngine.state.value !is LocalModelState.Failed) {
            LocalModelEngine.unloadNow()
        }
        super.onDestroy()
    }

    private suspend fun runLoad(modelKey: String) {
        val dao = KelvinDatabase.getInstance(applicationContext).dao()
        val record = dao.getDownloadedModel(modelKey)
        if (record == null) {
            notifyFailed("Model record not found.")
            return
        }
        val ok = LocalModelEngine.load(
            modelKey = record.modelKey,
            label = record.repoId.substringAfter('/'),
            path = record.localPath,
            format = record.format,
            settings = LocalLoadSettings.fromDevice(applicationContext)
        )
        if (!ok) {
            val message = (LocalModelEngine.state.value as? LocalModelState.Failed)?.message
                ?: "Could not load the model."
            notifyFailed(message)
            return
        }
        val ready = LocalModelEngine.state.value as? LocalModelState.Ready ?: return
        notifyReady(ready)
    }

    private fun notifyReady(ready: LocalModelState.Ready) {
        val info = ready.info
        val moe = if (info.isMixtureOfExperts) {
            " · MoE ${info.expertCount} experts, ${info.activeExpertsPerToken} active per token"
        } else {
            ""
        }
        val text = "${info.displayName} · ${info.runtimeId} · 127.0.0.1:${ready.port}$moe"
        postNotification("Kelvin local model ready", text)
    }

    private fun notifyFailed(message: String) {
        postNotification("Kelvin local model failed", message)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun postNotification(title: String, text: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(title, text))
    }

    private fun goForeground(title: String, text: String) {
        val notification = buildNotification(title, text)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, LocalModelService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Local model",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows the local model running in the background"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val ACTION_START = "com.example.kelvin.localai.START"
        private const val ACTION_STOP = "com.example.kelvin.localai.STOP"
        private const val EXTRA_MODEL_KEY = "modelKey"
        private const val CHANNEL_ID = "kelvin_local_model"
        private const val NOTIFICATION_ID = 4201

        /** Starts (or switches) the foreground service for a downloaded model record. */
        fun start(context: Context, modelKey: String) {
            val intent = Intent(context, LocalModelService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODEL_KEY, modelKey)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocalModelService::class.java).apply { action = ACTION_STOP }
            runCatching { context.startService(intent) }
        }
    }
}
