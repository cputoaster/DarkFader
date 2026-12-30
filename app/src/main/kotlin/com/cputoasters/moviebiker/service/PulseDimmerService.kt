package com.cputoasters.moviebiker.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.cputoasters.moviebiker.MainActivity
import com.cputoasters.moviebiker.MovieBikerApp
import com.cputoasters.moviebiker.R
import com.cputoasters.moviebiker.model.AppUiState
import com.cputoasters.moviebiker.model.PulseZoneStatus
import com.cputoasters.moviebiker.overlay.DimOverlayController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class PulseDimmerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var overlayController: DimOverlayController
    private lateinit var notificationManager: NotificationManager

    private var stateCollectorJob: Job? = null
    private var lastNotificationContent: String? = null
    private var isForegroundStarted = false

    private val repository by lazy {
        (application as MovieBikerApp).sessionRepository
    }

    override fun onCreate() {
        super.onCreate()
        overlayController = DimOverlayController(this)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopDimmerAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                startDimmerForeground()
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateCollectorJob?.cancel()
        stateCollectorJob = null
        overlayController.hideAndDetach()
        repository.setDimmerRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startDimmerForeground() {
        val currentState = repository.uiState.value
        val content = buildNotificationContent(currentState)
        val notification = buildNotification(content)

        if (!isForegroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val hasBtConnect = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.BLUETOOTH_CONNECT,
                ) == PackageManager.PERMISSION_GRANTED
                val fgsType = if (hasBtConnect) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                }
                startForeground(NOTIFICATION_ID, notification, fgsType)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundStarted = true
            lastNotificationContent = content
        } else {
            updateNotificationIfChanged(content)
        }

        repository.setDimmerRunning(true)
        if (stateCollectorJob == null) {
            stateCollectorJob = serviceScope.launch {
                repository.uiState.collect { state ->
                    overlayController.update(
                        dimmingState = state.dimmingState,
                        bpm = state.effectiveBpm,
                        config = state.zoneConfig,
                    )
                    updateNotificationIfChanged(buildNotificationContent(state))
                }
            }
        }
    }

    private fun stopDimmerAndSelf() {
        stateCollectorJob?.cancel()
        stateCollectorJob = null
        overlayController.hideAndDetach()
        repository.setDimmerRunning(false)
        isForegroundStarted = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateNotificationIfChanged(content: String) {
        if (content == lastNotificationContent) return
        lastNotificationContent = content
        notificationManager.notify(NOTIFICATION_ID, buildNotification(content))
    }

    private fun buildNotificationContent(state: AppUiState): String {
        val bpmLabel = state.effectiveBpm?.let { "$it bpm" } ?: "Waiting for sensor"
        val darknessPercent = (state.dimmingState.darkness * 100f).roundToInt()
        val zoneLabel = when (state.dimmingState.status) {
            PulseZoneStatus.IN_RANGE -> "In zone"
            PulseZoneStatus.BELOW_RANGE -> "Too low"
            PulseZoneStatus.ABOVE_RANGE -> "Too high"
            PulseZoneStatus.NO_SIGNAL -> "No signal"
        }
        val modeSuffix = if (state.isSimulationMode) " (Demo)" else ""
        return "$bpmLabel · $zoneLabel · Darkness $darknessPercent%$modeSuffix"
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val stopIntent = Intent(this, PulseDimmerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("MovieBiker Dimmer Active")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Stop Dimmer", stopPendingIntent)
            .build()
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "MovieBiker Dimmer Service",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shows live heart rate and lets you stop the screen dimmer."
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        notificationManager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_START = "com.cputoasters.moviebiker.action.START_DIMMER"
        const val ACTION_STOP = "com.cputoasters.moviebiker.action.STOP_DIMMER"

        private const val CHANNEL_ID = "pulse_dimmer_channel"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, PulseDimmerService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, PulseDimmerService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
