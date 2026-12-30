package com.cputoasters.darkfader.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cputoasters.darkfader.data.PulseSessionRepository
import com.cputoasters.darkfader.model.AppUiState
import com.cputoasters.darkfader.model.ConnectionState
import com.cputoasters.darkfader.model.PulseZoneConfig
import com.cputoasters.darkfader.model.PulseZoneStatus
import com.cputoasters.darkfader.model.ScannedSensor
import com.cputoasters.darkfader.service.PulseDimmerService
import com.cputoasters.darkfader.ui.theme.CinematicBorder
import com.cputoasters.darkfader.ui.theme.CinematicSurface
import com.cputoasters.darkfader.ui.theme.CinematicSurfaceHigh
import com.cputoasters.darkfader.ui.theme.HighPulseCoral
import com.cputoasters.darkfader.ui.theme.InZoneEmerald
import com.cputoasters.darkfader.ui.theme.LowPulseAmber
import com.cputoasters.darkfader.ui.theme.MutedText
import com.cputoasters.darkfader.ui.theme.AccentBlue
import com.cputoasters.darkfader.ui.theme.PrimaryText
import kotlin.math.roundToInt

private data class PermissionStatus(
    val bluetoothGranted: Boolean,
    val overlayGranted: Boolean,
    val notificationsGranted: Boolean,
) {
    val allGranted: Boolean
        get() = bluetoothGranted && overlayGranted && notificationsGranted
}

private fun checkPermissions(context: Context): PermissionStatus {
    val btScan = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.BLUETOOTH_SCAN,
    ) == PackageManager.PERMISSION_GRANTED
    val btConnect = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.BLUETOOTH_CONNECT,
    ) == PackageManager.PERMISSION_GRANTED
    val overlay = Settings.canDrawOverlays(context)
    val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    return PermissionStatus(
        bluetoothGranted = btScan && btConnect,
        overlayGranted = overlay,
        notificationsGranted = notifications,
    )
}

@Composable
fun DarkFaderScreen(
    repository: PulseSessionRepository,
) {
    val uiState by repository.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var permissions by remember { mutableStateOf(checkPermissions(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissions = checkPermissions(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        permissions = checkPermissions(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        permissions = checkPermissions(context)
    }

    val requestBluetooth = {
        bluetoothPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
            ),
        )
    }

    val requestOverlay = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        context.startActivity(intent)
    }

    val requestNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val onToggleDimmer = {
        if (uiState.isDimmerRunning) {
            PulseDimmerService.stop(context)
        } else if (!permissions.bluetoothGranted) {
            requestBluetooth()
        } else if (!Settings.canDrawOverlays(context)) {
            requestOverlay()
        } else {
            PulseDimmerService.start(context)
        }
    }

    val onScanClick = {
        if (!permissions.bluetoothGranted) {
            requestBluetooth()
        } else if (uiState.connectionState is ConnectionState.Scanning) {
            repository.stopScan()
        } else {
            repository.startScan()
        }
    }

    val onReconnectClick = {
        if (!permissions.bluetoothGranted) {
            requestBluetooth()
        } else {
            repository.reconnectSavedSensor()
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        color = MaterialTheme.colorScheme.background,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            val isExpanded = maxWidth >= 700.dp

            Column(modifier = Modifier.fillMaxSize()) {
                AppHeader(uiState = uiState)
                Spacer(modifier = Modifier.height(14.dp))

                if (isExpanded) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.46f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            LiveMonitorCard(
                                uiState = uiState,
                                bluetoothGranted = permissions.bluetoothGranted,
                                overlayGranted = permissions.overlayGranted,
                                onToggleDimmer = onToggleDimmer,
                            )
                            if (!permissions.allGranted) {
                                PermissionsCard(
                                    permissions = permissions,
                                    onRequestBluetooth = requestBluetooth,
                                    onRequestOverlay = requestOverlay,
                                    onRequestNotifications = requestNotifications,
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(0.54f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            SensorPairingCard(
                                uiState = uiState,
                                bluetoothGranted = permissions.bluetoothGranted,
                                onScanToggle = onScanClick,
                                onReconnectSaved = onReconnectClick,
                                onConnectSensor = { sensor ->
                                    if (!permissions.bluetoothGranted) {
                                        requestBluetooth()
                                    } else {
                                        repository.connect(sensor)
                                    }
                                },
                                onDisconnect = repository::disconnect,
                                onShowAllChanged = repository::setShowAllBleDevices,
                            )
                            PulseRangeCard(
                                zoneConfig = uiState.zoneConfig,
                                onLowerChange = repository::updateLowerBpm,
                                onUpperChange = repository::updateUpperBpm,
                                onBoundsChange = repository::updateBounds,
                                onFadeRangeChange = repository::updateFadeRangeBpm,
                                onShowCueChange = repository::setShowOverlayCue,
                            )
                            SimulationModeCard(
                                uiState = uiState,
                                onToggleSimulation = repository::setSimulationMode,
                                onSimulatedBpmChange = repository::setSimulatedBpm,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (!permissions.allGranted) {
                            PermissionsCard(
                                permissions = permissions,
                                onRequestBluetooth = requestBluetooth,
                                onRequestOverlay = requestOverlay,
                                onRequestNotifications = requestNotifications,
                            )
                        }
                        LiveMonitorCard(
                            uiState = uiState,
                            bluetoothGranted = permissions.bluetoothGranted,
                            overlayGranted = permissions.overlayGranted,
                            onToggleDimmer = onToggleDimmer,
                        )
                        SensorPairingCard(
                            uiState = uiState,
                            bluetoothGranted = permissions.bluetoothGranted,
                            onScanToggle = onScanClick,
                            onReconnectSaved = onReconnectClick,
                            onConnectSensor = { sensor ->
                                if (!permissions.bluetoothGranted) {
                                    requestBluetooth()
                                } else {
                                    repository.connect(sensor)
                                }
                            },
                            onDisconnect = repository::disconnect,
                            onShowAllChanged = repository::setShowAllBleDevices,
                        )
                        PulseRangeCard(
                            zoneConfig = uiState.zoneConfig,
                            onLowerChange = repository::updateLowerBpm,
                            onUpperChange = repository::updateUpperBpm,
                            onBoundsChange = repository::updateBounds,
                            onFadeRangeChange = repository::updateFadeRangeBpm,
                            onShowCueChange = repository::setShowOverlayCue,
                        )
                        SimulationModeCard(
                            uiState = uiState,
                            onToggleSimulation = repository::setSimulationMode,
                            onSimulatedBpmChange = repository::setSimulatedBpm,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AppHeader(uiState: AppUiState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AccentBlue.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = AccentBlue,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column {
                Text(
                    text = "Dark Fader",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryText,
                )
                Text(
                    text = "Keep spinning to keep the movie bright",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
        }

        if (uiState.isDimmerRunning) {
            Surface(
                color = InZoneEmerald.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, InZoneEmerald.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(InZoneEmerald),
                    )
                    Text(
                        text = "Dimmer Active",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = InZoneEmerald,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CinematicSurface),
        border = BorderStroke(1.dp, CinematicBorder),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun LiveMonitorCard(
    uiState: AppUiState,
    bluetoothGranted: Boolean,
    overlayGranted: Boolean,
    onToggleDimmer: () -> Unit,
) {
    val darknessPercent = (uiState.dimmingState.darkness * 100f).roundToInt()
    val statusColor = when (uiState.dimmingState.status) {
        PulseZoneStatus.IN_RANGE -> InZoneEmerald
        PulseZoneStatus.BELOW_RANGE -> LowPulseAmber
        PulseZoneStatus.ABOVE_RANGE -> HighPulseCoral
        PulseZoneStatus.NO_SIGNAL -> MutedText
    }
    val statusLabel = when (uiState.dimmingState.status) {
        PulseZoneStatus.IN_RANGE -> "IN ZONE"
        PulseZoneStatus.BELOW_RANGE -> "TOO LOW (${uiState.dimmingState.deltaBpm} bpm)"
        PulseZoneStatus.ABOVE_RANGE -> "TOO HIGH (+${uiState.dimmingState.deltaBpm} bpm)"
        PulseZoneStatus.NO_SIGNAL -> "NO SIGNAL"
    }

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Live Heart Rate",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryText,
                )
                if (uiState.isSimulationMode) {
                    BadgePill(text = "DEMO", color = AccentBlue)
                }
            }

            BadgePill(
                text = "Darkness: $darknessPercent%",
                color = if (darknessPercent > 0) statusColor else MutedText,
            )
        }

        // BPM readout + status chip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(CinematicSurfaceHigh)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = uiState.effectiveBpm?.toString() ?: "--",
                    style = TextStyle(
                        fontSize = 68.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        color = if (uiState.effectiveBpm != null) PrimaryText else MutedText,
                    ),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "BPM",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MutedText,
                    modifier = Modifier.padding(bottom = 14.dp),
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BadgePill(text = statusLabel, color = statusColor)
                Text(
                    text = "Target ${uiState.zoneConfig.lowerBpm}–${uiState.zoneConfig.upperBpm} bpm",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
        }

        // Dimming curve bar
        ZoneDimmingCurveBar(
            bpm = uiState.effectiveBpm,
            config = uiState.zoneConfig,
            markerColor = statusColor,
        )

        // Start / Stop Movie Dimmer CTA
        Button(
            onClick = onToggleDimmer,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (uiState.isDimmerRunning) HighPulseCoral else InZoneEmerald,
                contentColor = Color.White,
            ),
        ) {
            Icon(
                imageVector = if (uiState.isDimmerRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    uiState.isDimmerRunning -> "Stop Movie Dimmer"
                    !bluetoothGranted -> "Grant Bluetooth & Start"
                    !overlayGranted -> "Grant Overlay & Start Dimmer"
                    else -> "Start Movie Dimmer"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        Text(
            text = if (uiState.isDimmerRunning) {
                "Open Netflix, YouTube, or Plex now. The screen stays clear inside your zone and fades to black at ${uiState.zoneConfig.fadeRangeBpm} bpm outside."
            } else {
                "Runs quietly in the background over video apps. No overlay sits on screen while your pulse is inside ${uiState.zoneConfig.lowerBpm}–${uiState.zoneConfig.upperBpm} bpm."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MutedText,
        )
    }
}

@Composable
private fun ZoneDimmingCurveBar(
    bpm: Int?,
    config: PulseZoneConfig,
    markerColor: Color,
) {
    val fade = config.fadeRangeBpm.coerceAtLeast(1)
    val displayMin = (config.lowerBpm - fade - 5).toFloat()
    val displayMax = (config.upperBpm + fade + 5).toFloat()
    val totalSpan = (displayMax - displayMin).coerceAtLeast(1f)

    fun frac(value: Int): Float = ((value - displayMin) / totalSpan).coerceIn(0f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Brightness Zone & Fade Curve",
            style = MaterialTheme.typography.labelMedium,
            color = MutedText,
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
        ) {
            val barHeight = 16.dp.toPx()
            val barTop = (size.height - barHeight) / 2f
            val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())

            val darkLowX = frac(config.lowerBpm - fade) * size.width
            val lowX = frac(config.lowerBpm) * size.width
            val highX = frac(config.upperBpm) * size.width
            val darkHighX = frac(config.upperBpm + fade) * size.width

            val gradient = Brush.horizontalGradient(
                0f to Color.Black,
                frac(config.lowerBpm - fade) to Color.Black,
                frac(config.lowerBpm) to InZoneEmerald,
                frac(config.upperBpm) to InZoneEmerald,
                frac(config.upperBpm + fade) to Color.Black,
                1f to Color.Black,
            )

            drawRoundRect(
                brush = gradient,
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = corner,
            )
            drawRoundRect(
                color = CinematicBorder,
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = corner,
                style = Stroke(width = 1.dp.toPx()),
            )

            // Tick lines at black/zone boundaries
            listOf(darkLowX, lowX, highX, darkHighX).forEach { x ->
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(x, barTop - 3.dp.toPx()),
                    end = Offset(x, barTop + barHeight + 3.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }

            // Moving marker for current BPM
            if (bpm != null && bpm > 0) {
                val markerX = frac(bpm) * size.width
                val centerY = size.height / 2f
                drawCircle(
                    color = Color.Black.copy(alpha = 0.7f),
                    radius = 12.dp.toPx(),
                    center = Offset(markerX, centerY),
                )
                drawCircle(
                    color = markerColor,
                    radius = 9.5.dp.toPx(),
                    center = Offset(markerX, centerY),
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = Offset(markerX, centerY),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "≤${config.lowerBpm - fade} dark",
                style = MaterialTheme.typography.labelSmall,
                color = MutedText,
            )
            Text(
                text = "${config.lowerBpm}–${config.upperBpm} bright",
                style = MaterialTheme.typography.labelSmall,
                color = InZoneEmerald,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "≥${config.upperBpm + fade} dark",
                style = MaterialTheme.typography.labelSmall,
                color = MutedText,
            )
        }
    }
}

@Composable
private fun PermissionsCard(
    permissions: PermissionStatus,
    onRequestBluetooth: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestNotifications: () -> Unit,
) {
    SectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = LowPulseAmber,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Permissions Needed",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryText,
            )
        }

        if (!permissions.bluetoothGranted) {
            PermissionRow(
                icon = Icons.Default.Bluetooth,
                title = "Nearby Devices (Bluetooth)",
                subtitle = "Scan and connect to a Bluetooth heart rate monitor.",
                buttonText = "Grant",
                onClick = onRequestBluetooth,
            )
        }
        if (!permissions.overlayGranted) {
            PermissionRow(
                icon = Icons.Default.Layers,
                title = "Display Over Other Apps",
                subtitle = "Darken the screen while watching movies.",
                buttonText = "Allow",
                onClick = onRequestOverlay,
            )
        }
        if (!permissions.notificationsGranted) {
            PermissionRow(
                icon = Icons.Default.Notifications,
                title = "Notifications",
                subtitle = "Show the live heart rate & Stop button.",
                buttonText = "Allow",
                onClick = onRequestNotifications,
            )
        }
    }
}

@Composable
private fun PermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    buttonText: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CinematicSurfaceHigh)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LowPulseAmber,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = PrimaryText,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )
        }
        FilledTonalButton(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Text(text = buttonText)
        }
    }
}

@Composable
private fun SensorPairingCard(
    uiState: AppUiState,
    bluetoothGranted: Boolean,
    onScanToggle: () -> Unit,
    onReconnectSaved: () -> Unit,
    onConnectSensor: (ScannedSensor) -> Unit,
    onDisconnect: () -> Unit,
    onShowAllChanged: (Boolean) -> Unit,
) {
    val connection = uiState.connectionState
    val filteredSensors = remember(uiState.scannedSensors, uiState.showAllBleDevices) {
        if (uiState.showAllBleDevices) {
            uiState.scannedSensors
        } else {
            uiState.scannedSensors.filter { it.advertisesHeartRate || it.isKnownHrBrand }
        }
    }

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = when (connection) {
                        is ConnectionState.Connected -> Icons.Default.BluetoothConnected
                        is ConnectionState.Scanning -> Icons.AutoMirrored.Filled.BluetoothSearching
                        else -> Icons.Default.Bluetooth
                    },
                    contentDescription = null,
                    tint = when (connection) {
                        is ConnectionState.Connected -> InZoneEmerald
                        is ConnectionState.Error -> HighPulseCoral
                        else -> AccentBlue
                    },
                )
                Text(
                    text = "Heart Rate Sensor",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryText,
                )
            }

            if (connection is ConnectionState.Connected) {
                BadgePill(text = "CONNECTED", color = InZoneEmerald)
            } else if (connection is ConnectionState.Connecting) {
                BadgePill(text = "CONNECTING", color = AccentBlue)
            } else if (connection is ConnectionState.Scanning) {
                BadgePill(text = "SCANNING", color = AccentBlue)
            }
        }

        when (connection) {
            is ConnectionState.Connected -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(InZoneEmerald.copy(alpha = 0.1f))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = connection.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryText,
                        )
                        Text(
                            text = connection.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            connection.batteryPercent?.let { battery ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.BatteryChargingFull,
                                        contentDescription = null,
                                        tint = InZoneEmerald,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "$battery%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimaryText,
                                    )
                                }
                            }
                            uiState.sensorContactDetected?.let { contact ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (contact) Icons.Default.CheckCircle else Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = if (contact) InZoneEmerald else LowPulseAmber,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = if (contact) "Good skin contact" else "Adjust strap contact",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (contact) InZoneEmerald else LowPulseAmber,
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(onClick = onDisconnect) {
                        Text("Disconnect")
                    }
                }
            }

            is ConnectionState.Connecting -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CinematicSurfaceHigh)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = AccentBlue,
                        )
                        Column {
                            Text(
                                text = "Connecting to ${connection.name}…",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = PrimaryText,
                            )
                            Text(
                                text = connection.address,
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedText,
                            )
                        }
                    }
                    OutlinedButton(onClick = onDisconnect) {
                        Text("Cancel")
                    }
                }
            }

            else -> {
                if (connection is ConnectionState.Error) {
                    Surface(
                        color = HighPulseCoral.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HighPulseCoral.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            text = connection.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = HighPulseCoral,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                        )
                    }
                }

                // Reconnect button if a sensor was previously paired
                if (!uiState.savedSensorAddress.isNullOrBlank()) {
                    Button(
                        onClick = onReconnectSaved,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentBlue,
                            contentColor = Color(0xFF041C2C),
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Reconnect ${uiState.savedSensorName ?: "Heart Rate Sensor"}",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = onScanToggle,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        if (connection is ConnectionState.Scanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = AccentBlue,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Stop Scan")
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.BluetoothSearching,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (bluetoothGranted) "Scan for Sensors" else "Grant Bluetooth & Scan",
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Show all BLE devices",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                    Switch(
                        checked = uiState.showAllBleDevices,
                        onCheckedChange = onShowAllChanged,
                        colors = SwitchDefaults.colors(checkedTrackColor = AccentBlue),
                    )
                }

                if (filteredSensors.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredSensors.take(8).forEach { sensor ->
                            SensorRow(
                                sensor = sensor,
                                onClick = { onConnectSensor(sensor) },
                            )
                        }
                    }
                } else if (connection is ConnectionState.Scanning) {
                    Text(
                        text = "Searching for nearby heart rate sensors…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }

                Text(
                    text = "Works with any Bluetooth LE heart rate monitor (Polar, Garmin, Wahoo, Coospo, etc.) broadcasting standard HR (0x180D).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
        }
    }
}

@Composable
private fun SensorRow(
    sensor: ScannedSensor,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CinematicSurfaceHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = sensor.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (sensor.advertisesHeartRate) {
                    BadgePill(text = "HR", color = InZoneEmerald)
                } else if (sensor.isKnownHrBrand) {
                    BadgePill(text = "HR Sensor", color = AccentBlue)
                }
            }
            Text(
                text = "${sensor.address} · ${sensor.rssi} dBm",
                style = MaterialTheme.typography.labelSmall,
                color = MutedText,
            )
        }
        Text(
            text = "Connect",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = AccentBlue,
        )
    }
}

@Composable
private fun PulseRangeCard(
    zoneConfig: PulseZoneConfig,
    onLowerChange: (Int) -> Unit,
    onUpperChange: (Int) -> Unit,
    onBoundsChange: (Int, Int) -> Unit,
    onFadeRangeChange: (Int) -> Unit,
    onShowCueChange: (Boolean) -> Unit,
) {
    val sliderRange = 50f..210f
    val lowerSlider = zoneConfig.lowerBpm.toFloat().coerceIn(sliderRange.start, sliderRange.endInclusive)
    val upperSlider = zoneConfig.upperBpm.toFloat().coerceIn(sliderRange.start, sliderRange.endInclusive)

    SectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = null,
                tint = InZoneEmerald,
            )
            Text(
                text = "Target Pulse Range",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryText,
            )
        }

        RangeSlider(
            value = lowerSlider..upperSlider,
            onValueChange = { range ->
                val newLower = range.start.roundToInt()
                val newUpper = range.endInclusive.roundToInt()
                if (newUpper - newLower >= PulseZoneConfig.MIN_RANGE_GAP) {
                    onBoundsChange(newLower, newUpper)
                }
            },
            valueRange = sliderRange,
            colors = SliderDefaults.colors(
                thumbColor = InZoneEmerald,
                activeTrackColor = InZoneEmerald,
                inactiveTrackColor = CinematicSurfaceHigh,
            ),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LimitStepperControl(
                modifier = Modifier.weight(1f),
                label = "Lower Limit",
                bpm = zoneConfig.lowerBpm,
                accentColor = LowPulseAmber,
                onAdjust = { delta -> onLowerChange(zoneConfig.lowerBpm + delta) },
            )
            LimitStepperControl(
                modifier = Modifier.weight(1f),
                label = "Upper Limit",
                bpm = zoneConfig.upperBpm,
                accentColor = HighPulseCoral,
                onAdjust = { delta -> onUpperChange(zoneConfig.upperBpm + delta) },
            )
        }

        Text(
            text = "Normal brightness: ${zoneConfig.lowerBpm}–${zoneConfig.upperBpm} bpm. Completely dark at ≤ ${zoneConfig.lowerBpm - zoneConfig.fadeRangeBpm} bpm or ≥ ${zoneConfig.upperBpm + zoneConfig.fadeRangeBpm} bpm.",
            style = MaterialTheme.typography.bodySmall,
            color = MutedText,
        )

        FadeRangeControl(
            fadeRangeBpm = zoneConfig.fadeRangeBpm,
            onAdjust = { delta -> onFadeRangeChange(zoneConfig.fadeRangeBpm + delta) },
        )

        HorizontalDivider(color = CinematicBorder)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Show BPM cue while darkened",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PrimaryText,
                )
                Text(
                    text = "Subtle low-glare nudge when outside your range.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
            Switch(
                checked = zoneConfig.showOverlayCue,
                onCheckedChange = onShowCueChange,
                colors = SwitchDefaults.colors(checkedTrackColor = InZoneEmerald),
            )
        }
    }
}

@Composable
private fun FadeRangeControl(
    fadeRangeBpm: Int,
    onAdjust: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CinematicSurfaceHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Fade-to-Black Margin",
                    style = MaterialTheme.typography.labelLarge,
                    color = PrimaryText,
                )
                Text(
                    text = "Full dark at $fadeRangeBpm bpm outside range",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
            Text(
                text = "$fadeRangeBpm bpm",
                style = TextStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                    color = AccentBlue,
                ),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            StepButton(label = "−5", modifier = Modifier.weight(1f)) { onAdjust(-5) }
            StepButton(label = "−1", modifier = Modifier.weight(1f)) { onAdjust(-1) }
            StepButton(label = "+1", modifier = Modifier.weight(1f)) { onAdjust(+1) }
            StepButton(label = "+5", modifier = Modifier.weight(1f)) { onAdjust(+5) }
        }
    }
}

@Composable
private fun LimitStepperControl(
    modifier: Modifier = Modifier,
    label: String,
    bpm: Int,
    accentColor: Color,
    onAdjust: (Int) -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(CinematicSurfaceHigh)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MutedText,
        )
        Text(
            text = "$bpm bpm",
            style = TextStyle(
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
                color = accentColor,
            ),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            StepButton(label = "−5", modifier = Modifier.weight(1f)) { onAdjust(-5) }
            StepButton(label = "−1", modifier = Modifier.weight(1f)) { onAdjust(-1) }
            StepButton(label = "+1", modifier = Modifier.weight(1f)) { onAdjust(+1) }
            StepButton(label = "+5", modifier = Modifier.weight(1f)) { onAdjust(+5) }
        }
    }
}

@Composable
private fun StepButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        color = CinematicSurface,
        border = BorderStroke(1.dp, CinematicBorder),
        shape = RoundedCornerShape(10.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryText,
            )
        }
    }
}

@Composable
private fun SimulationModeCard(
    uiState: AppUiState,
    onToggleSimulation: (Boolean) -> Unit,
    onSimulatedBpmChange: (Int) -> Unit,
) {
    val zone = uiState.zoneConfig
    val minSim = (zone.lowerBpm - 15).coerceAtLeast(30)
    val maxSim = (zone.upperBpm + 15).coerceAtMost(220)
    val clampedSim = uiState.simulatedBpm.coerceIn(minSim, maxSim)

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = null,
                    tint = AccentBlue,
                )
                Column {
                    Text(
                        text = "Simulate Heart Rate (Demo Mode)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryText,
                    )
                    Text(
                        text = "Test the screen dimmer without wearing a heart rate sensor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
            }
            Switch(
                checked = uiState.isSimulationMode,
                onCheckedChange = onToggleSimulation,
                colors = SwitchDefaults.colors(checkedTrackColor = AccentBlue),
            )
        }

        if (uiState.isSimulationMode) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Simulated Pulse",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                    Text(
                        text = "$clampedSim bpm",
                        style = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            color = AccentBlue,
                        ),
                    )
                }
                Slider(
                    value = clampedSim.toFloat(),
                    onValueChange = { onSimulatedBpmChange(it.roundToInt()) },
                    valueRange = minSim.toFloat()..maxSim.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = AccentBlue,
                        activeTrackColor = AccentBlue,
                        inactiveTrackColor = CinematicSurfaceHigh,
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onSimulatedBpmChange((zone.lowerBpm - 10).coerceAtLeast(30)) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text("Too Low", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onSimulatedBpmChange((zone.lowerBpm + zone.upperBpm) / 2) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text("In Zone", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onSimulatedBpmChange((zone.upperBpm + 10).coerceAtMost(220)) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text("Too High", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgePill(
    text: String,
    color: Color,
) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
