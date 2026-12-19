package com.example.ui.screens

import android.view.Surface
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ScreenLockLandscape
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.exif.ExifMetadataWriter
import com.example.model.ControlTab
import com.example.model.FocusMode
import com.example.model.IntervalBounds
import com.example.model.OrientationLock
import com.example.model.ShootingMode
import com.example.model.WhiteBalanceMode
import com.example.sensor.SensorTelemetryManager
import com.example.ui.CameraUiState
import com.example.ui.CameraViewModel
import com.example.ui.components.ExifGalleryOverlay
import com.example.ui.components.ProControlRack
import com.example.ui.theme.CineAmber
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SafetyCrimson
import com.example.ui.theme.SignalEmerald
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun CameraScreen(
  uiState: CameraUiState,
  hasCameraPermission: Boolean,
  hasLocationPermission: Boolean,
  onRequestCameraPermission: () -> Unit,
  onRequestLocationPermission: () -> Unit,
  viewModel: CameraViewModel,
) {
  if (!hasCameraPermission) {
    CameraPermissionScreen(onRequestCameraPermission = onRequestCameraPermission)
    return
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

  val targetRotation =
    if (uiState.settings.orientationLock == OrientationLock.LANDSCAPE) {
      Surface.ROTATION_90
    } else {
      Surface.ROTATION_0
    }

  LaunchedEffect(targetRotation, previewViewRef) {
    viewModel.updateTargetRotation(targetRotation)
  }

  var showFlash by remember { mutableStateOf(false) }
  LaunchedEffect(uiState.shutterFlashToken) {
    if (uiState.shutterFlashToken > 0L) {
      showFlash = true
      delay(80L)
      showFlash = false
    }
  }

  LaunchedEffect(uiState.statusMessage) {
    if (uiState.statusMessage != null) {
      delay(2800L)
      viewModel.clearStatusMessage()
    }
  }

  Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val isWideOrLandscape = maxWidth > maxHeight || maxWidth >= 720.dp

      if (isWideOrLandscape) {
        Row(
          modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
          Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            CameraPreviewSurface(
              showGrid = uiState.settings.showGrid,
              showFlash = showFlash,
              focusPoint = uiState.focusReticlePoint,
              onPreviewCreated = { pv ->
                previewViewRef = pv
                viewModel.bindCamera(lifecycleOwner, pv, targetRotation)
              },
              onTapToFocus = { x, y -> viewModel.onTapToFocus(x, y) },
            )

            TelemetryHudStrip(
              uiState = uiState,
              hasLocationPermission = hasLocationPermission,
              onRequestLocationPermission = onRequestLocationPermission,
              onToggleOrientation = viewModel::toggleOrientationLock,
              onToggleGrid = viewModel::toggleGrid,
              modifier = Modifier.align(Alignment.TopCenter).padding(10.dp),
            )

            Column(
              modifier = Modifier.align(Alignment.BottomCenter).padding(10.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              StatusMessageBanner(uiState.statusMessage)
              LiveExposurePill(uiState = uiState)
            }
          }

          Surface(
            color = ObsidianSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier.width(356.dp).fillMaxHeight(),
          ) {
            Column(
              modifier = Modifier.fillMaxSize().padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ShootingModeSelector(
                currentMode = uiState.settings.shootingMode,
                onSelectMode = viewModel::setShootingMode,
              )

              ControlTabStrip(
                selectedTab = uiState.selectedTab ?: ControlTab.EXPOSURE,
                onSelectTab = { viewModel.selectTab(it) },
              )

              Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                ProControlRack(
                  selectedTab = uiState.selectedTab ?: ControlTab.EXPOSURE,
                  settings = uiState.settings,
                  capabilities = uiState.capabilities,
                  liveMetrics = uiState.liveMetrics,
                  telemetry = uiState.telemetry,
                  activeSpeedRule = uiState.activeSpeedRule,
                  onSetEv = viewModel::setExposureCompensation,
                  onSetShutterManual = viewModel::setShutterManual,
                  onSetShutterNs = viewModel::setShutterSpeedNs,
                  onSetIsoManual = viewModel::setIsoManual,
                  onSetIsoValue = viewModel::setIsoValue,
                  onSetFocusMode = viewModel::setFocusMode,
                  onSetManualFocus = viewModel::setManualFocusNormalized,
                  onSetWbMode = viewModel::setWhiteBalanceMode,
                  onSetIntervalUs = viewModel::setIntervalUs,
                  onSetMaxDurationSec = viewModel::setMaxDurationSeconds,
                  onSetOrientationLock = viewModel::setOrientationLock,
                  onSetSpeedSensitivity = viewModel::setSpeedSensitivityMultiplier,
                  onResetSpeedEstimate = viewModel::resetSpeedEstimate,
                  onUpdateSpeedRule = viewModel::updateSpeedRule,
                  onAdjustSpeedBoundary = viewModel::adjustSpeedBoundary,
                  onResetSpeedRules = viewModel::resetDefaultSpeedRules,
                  modifier = Modifier.fillMaxSize(),
                )
              }

              ShutterActionRow(
                uiState = uiState,
                onShutter = viewModel::onShutterPressed,
                onOpenGallery = { viewModel.openGallery(true) },
                onSwitchCamera = viewModel::toggleCameraLens,
              )
            }
          }
        }
      } else {
        Column(modifier = Modifier.fillMaxSize()) {
          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            CameraPreviewSurface(
              showGrid = uiState.settings.showGrid,
              showFlash = showFlash,
              focusPoint = uiState.focusReticlePoint,
              onPreviewCreated = { pv ->
                previewViewRef = pv
                viewModel.bindCamera(lifecycleOwner, pv, targetRotation)
              },
              onTapToFocus = { x, y -> viewModel.onTapToFocus(x, y) },
            )

            TelemetryHudStrip(
              uiState = uiState,
              hasLocationPermission = hasLocationPermission,
              onRequestLocationPermission = onRequestLocationPermission,
              onToggleOrientation = viewModel::toggleOrientationLock,
              onToggleGrid = viewModel::toggleGrid,
              modifier =
                Modifier.align(Alignment.TopCenter)
                  .statusBarsPadding()
                  .padding(horizontal = 10.dp, vertical = 6.dp),
            )

            Column(
              modifier =
                Modifier.align(Alignment.BottomCenter)
                  .fillMaxWidth()
                  .padding(horizontal = 10.dp, vertical = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              StatusMessageBanner(uiState.statusMessage)

              AnimatedVisibility(
                visible = uiState.selectedTab != null,
                enter = fadeIn(),
                exit = fadeOut(),
              ) {
                uiState.selectedTab?.let { tab ->
                  ProControlRack(
                    selectedTab = tab,
                    settings = uiState.settings,
                    capabilities = uiState.capabilities,
                    liveMetrics = uiState.liveMetrics,
                    telemetry = uiState.telemetry,
                    activeSpeedRule = uiState.activeSpeedRule,
                    onSetEv = viewModel::setExposureCompensation,
                    onSetShutterManual = viewModel::setShutterManual,
                    onSetShutterNs = viewModel::setShutterSpeedNs,
                    onSetIsoManual = viewModel::setIsoManual,
                    onSetIsoValue = viewModel::setIsoValue,
                    onSetFocusMode = viewModel::setFocusMode,
                    onSetManualFocus = viewModel::setManualFocusNormalized,
                    onSetWbMode = viewModel::setWhiteBalanceMode,
                    onSetIntervalUs = viewModel::setIntervalUs,
                    onSetMaxDurationSec = viewModel::setMaxDurationSeconds,
                    onSetOrientationLock = viewModel::setOrientationLock,
                    onSetSpeedSensitivity = viewModel::setSpeedSensitivityMultiplier,
                    onResetSpeedEstimate = viewModel::resetSpeedEstimate,
                    onUpdateSpeedRule = viewModel::updateSpeedRule,
                    onAdjustSpeedBoundary = viewModel::adjustSpeedBoundary,
                    onResetSpeedRules = viewModel::resetDefaultSpeedRules,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 310.dp),
                  )
                }
              }

              LiveExposurePill(uiState = uiState)
            }
          }

          Surface(
            color = ObsidianSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier =
                Modifier.fillMaxWidth()
                  .navigationBarsPadding()
                  .padding(horizontal = 12.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ShootingModeSelector(
                currentMode = uiState.settings.shootingMode,
                onSelectMode = viewModel::setShootingMode,
              )

              ControlTabStrip(
                selectedTab = uiState.selectedTab,
                onSelectTab = viewModel::selectTab,
              )

              ShutterActionRow(
                uiState = uiState,
                onShutter = viewModel::onShutterPressed,
                onOpenGallery = { viewModel.openGallery(true) },
                onSwitchCamera = viewModel::toggleCameraLens,
              )
            }
          }
        }
      }
    }

    if (uiState.showGallerySheet) {
      ExifGalleryOverlay(
        photos = uiState.capturedPhotos,
        selectedPhoto = uiState.selectedPhotoForExif,
        onSelectPhoto = { viewModel.selectPhotoForExif(it) },
        onBuildCsvReport = viewModel::buildExifCsvReport,
        onExportMessage = { viewModel.setStatusMessage(it) },
        onDismiss = { viewModel.openGallery(false) },
      )
    }
  }
}

@Composable
private fun CameraPreviewSurface(
  showGrid: Boolean,
  showFlash: Boolean,
  focusPoint: android.graphics.PointF?,
  onPreviewCreated: (PreviewView) -> Unit,
  onTapToFocus: (Float, Float) -> Unit,
) {
  Box(
    modifier =
      Modifier.fillMaxSize().pointerInput(Unit) {
        detectTapGestures { offset -> onTapToFocus(offset.x, offset.y) }
      },
  ) {
    AndroidView(
      factory = { ctx ->
        PreviewView(ctx).apply {
          layoutParams =
            ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.MATCH_PARENT,
            )
          scaleType = PreviewView.ScaleType.FILL_CENTER
          implementationMode = PreviewView.ImplementationMode.COMPATIBLE
          onPreviewCreated(this)
        }
      },
      modifier = Modifier.fillMaxSize(),
    )

    if (showGrid) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val lineColor = Color.White.copy(alpha = 0.22f)
        val stroke = 1.dp.toPx()
        drawLine(lineColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), stroke)
        drawLine(lineColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), stroke)
        drawLine(lineColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), stroke)
        drawLine(lineColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), stroke)
      }
    }

    if (focusPoint != null) {
      val density = LocalDensity.current
      val halfPx = with(density) { 28.dp.toPx() }
      Box(
        modifier =
          Modifier.offset {
              IntOffset((focusPoint.x - halfPx).roundToInt(), (focusPoint.y - halfPx).roundToInt())
            }
            .size(56.dp)
            .border(2.dp, CineAmber, RoundedCornerShape(10.dp)),
      )
    }

    if (showFlash) {
      Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.55f)))
    }
  }
}

@Composable
private fun TelemetryHudStrip(
  uiState: CameraUiState,
  hasLocationPermission: Boolean,
  onRequestLocationPermission: () -> Unit,
  onToggleOrientation: () -> Unit,
  onToggleGrid: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val telemetry = uiState.telemetry
  val settings = uiState.settings

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = ObsidianBg.copy(alpha = 0.80f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
  ) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(8.dp))
              .clickable(enabled = !hasLocationPermission) { onRequestLocationPermission() }
              .padding(horizontal = 4.dp, vertical = 2.dp)
              .testTag("gps_status_badge")
              .semantics(mergeDescendants = true) {},
        ) {
          val hasFix = telemetry.latitude != null
          Icon(
            imageVector = if (hasLocationPermission) Icons.Default.LocationOn else Icons.Default.LocationOff,
            contentDescription = "GPS状態",
            tint = if (hasFix) SignalEmerald else if (hasLocationPermission) CineAmber else SafetyCrimson,
            modifier = Modifier.size(16.dp),
          )
          val gpsLabel =
            when {
              !hasLocationPermission -> "GPS許可"
              hasFix -> {
                val acc = telemetry.horizontalAccuracyMeters?.let { String.format(Locale.US, "±%.0fm", it) } ?: "測位済"
                "GPS $acc"
              }
              else -> "GPS測位中"
            }
          Text(gpsLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
          Icon(Icons.Default.Explore, contentDescription = "方角", tint = CyanTelemetry, modifier = Modifier.size(15.dp))
          val compass = telemetry.effectiveCompassDeg
          val cardinal = SensorTelemetryManager.formatCardinalDirection(compass)
          Text(
            text = String.format(Locale.US, "%.0f°%s 傾%.0f°", compass, cardinal, telemetry.pitchDeg),
            style = MaterialTheme.typography.labelSmall,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
          Icon(Icons.Default.Speed, contentDescription = "推定速度", tint = SignalEmerald, modifier = Modifier.size(15.dp))
          Text(
            text = String.format(Locale.US, "%.1fkm/h", telemetry.estimatedSpeedKmh),
            style = MaterialTheme.typography.labelSmall,
            color = SignalEmerald,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onToggleGrid, modifier = Modifier.testTag("grid_toggle_button")) {
            Icon(
              Icons.Default.GridOn,
              contentDescription = "グリッド切替",
              tint = if (settings.showGrid) CineAmber else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(onClick = onToggleOrientation, modifier = Modifier.testTag("orientation_lock_button")) {
            Icon(
              imageVector =
                if (settings.orientationLock == OrientationLock.PORTRAIT) {
                  Icons.Default.ScreenLockPortrait
                } else {
                  Icons.Default.ScreenLockLandscape
                },
              contentDescription = stringResource(R.string.cd_toggle_orientation),
              tint = CineAmber,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      if (uiState.isSessionActive || settings.shootingMode != ShootingMode.SINGLE) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val modeSummary =
            when (settings.shootingMode) {
              ShootingMode.SINGLE -> "単写"
              ShootingMode.INTERVAL -> "連続 ${IntervalBounds.formatIntervalCompact(settings.intervalUs)}"
              ShootingMode.SPEED_TRIGGER -> {
                val r = uiState.activeSpeedRule
                val rateTxt = r?.rateLabel() ?: "待機"
                "速度連動 (${String.format(Locale.US, "%.1f", telemetry.estimatedSpeedKmh)}km/h → $rateTxt)"
              }
            }
          Text(
            text = if (uiState.isSessionActive) "● 撮影中: $modeSummary" else modeSummary,
            style = MaterialTheme.typography.labelSmall,
            color = if (uiState.isSessionActive) SafetyCrimson else CineAmber,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )

          val elapsedStr = CameraViewModel.formatDurationHms(uiState.sessionElapsedSeconds)
          val maxStr =
            if (settings.maxDurationSeconds > 0L) {
              "/${CameraViewModel.formatDurationHms(settings.maxDurationSeconds)}"
            } else ""
          Text(
            text = "$elapsedStr$maxStr · ${uiState.sessionShotCount}枚",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}

@Composable
private fun LiveExposurePill(uiState: CameraUiState) {
  val settings = uiState.settings
  val metrics = uiState.liveMetrics
  val caps = uiState.capabilities

  val ss =
    if (settings.isShutterManual) ExifMetadataWriter.formatShutterSpeed(settings.shutterSpeedNs)
    else ExifMetadataWriter.formatShutterSpeed(metrics.exposureTimeNs)
  val iso =
    if (settings.isIsoManual) "ISO ${settings.isoValue}"
    else metrics.iso?.let { "ISO $it" } ?: "ISO Auto"
  val ev =
    if (settings.isShutterManual || settings.isIsoManual) "M"
    else String.format(Locale.US, "%+.1fEV", settings.exposureCompensationIndex * caps.evStep.toFloat())
  val focus = if (settings.focusMode == FocusMode.AUTO) "AF" else "MF固定"
  val wb =
    when (settings.whiteBalanceMode) {
      WhiteBalanceMode.AUTO -> "AWB"
      WhiteBalanceMode.LOCK_CURRENT -> "WB固定"
      WhiteBalanceMode.DAYLIGHT -> "晴天"
      WhiteBalanceMode.CLOUDY -> "曇天"
      WhiteBalanceMode.TUNGSTEN -> "電球"
      WhiteBalanceMode.FLUORESCENT -> "蛍光"
    }

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = ObsidianBg.copy(alpha = 0.78f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
  ) {
    Text(
      text = "$ss · $iso · $ev · $focus · $wb",
      style = MaterialTheme.typography.labelMedium,
      color = CineAmber,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
    )
  }
}

@Composable
private fun StatusMessageBanner(message: String?) {
  AnimatedVisibility(visible = message != null, enter = fadeIn(), exit = fadeOut()) {
    if (message != null) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = ObsidianSurfaceElevated.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, CineAmber.copy(alpha = 0.6f)),
      ) {
        Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }
    }
  }
}

@Composable
private fun ShootingModeSelector(
  currentMode: ShootingMode,
  onSelectMode: (ShootingMode) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    ModeChip(
      label = stringResource(R.string.mode_single),
      selected = currentMode == ShootingMode.SINGLE,
      onClick = { onSelectMode(ShootingMode.SINGLE) },
      tag = "mode_single_chip",
      modifier = Modifier.weight(1f),
    )
    ModeChip(
      label = stringResource(R.string.mode_interval),
      selected = currentMode == ShootingMode.INTERVAL,
      onClick = { onSelectMode(ShootingMode.INTERVAL) },
      tag = "mode_interval_chip",
      modifier = Modifier.weight(1f),
    )
    ModeChip(
      label = stringResource(R.string.mode_speed),
      selected = currentMode == ShootingMode.SPEED_TRIGGER,
      onClick = { onSelectMode(ShootingMode.SPEED_TRIGGER) },
      tag = "mode_speed_chip",
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun ModeChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  tag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (selected) MaterialTheme.colorScheme.primaryContainer else ObsidianSurfaceElevated,
    border =
      BorderStroke(
        1.dp,
        if (selected) CineAmber else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
      ),
    modifier = modifier.minimumInteractiveComponentSize().clickable(onClick = onClick).testTag(tag),
  ) {
    Box(
      modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = if (selected) CineAmber else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun ControlTabStrip(
  selectedTab: ControlTab?,
  onSelectTab: (ControlTab) -> Unit,
) {
  val tabs =
    listOf(
      Triple(ControlTab.EXPOSURE, "露出·SS·ISO", Icons.Default.Exposure),
      Triple(ControlTab.FOCUS_WB, "AF·WB", Icons.Default.CenterFocusStrong),
      Triple(ControlTab.CONTINUOUS_TIMER, "間隔·時間·向き", Icons.Default.Timer),
      Triple(ControlTab.SPEED_TRIGGER, "速度連動", Icons.Default.Speed),
    )

  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    tabs.forEach { (tab, label, icon) ->
      val selected = selectedTab == tab
      TabButton(
        label = label,
        icon = icon,
        selected = selected,
        onClick = { onSelectTab(tab) },
        tag = "tab_${tab.name.lowercase(Locale.US)}",
      )
    }
  }
}

@Composable
private fun TabButton(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  tag: String,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (selected) ObsidianSurfaceElevated else Color.Transparent,
    border =
      BorderStroke(
        1.dp,
        if (selected) CineAmber else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
      ),
    modifier = Modifier.minimumInteractiveComponentSize().clickable(onClick = onClick).testTag(tag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) CineAmber else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) CineAmber else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ShutterActionRow(
  uiState: CameraUiState,
  onShutter: () -> Unit,
  onOpenGallery: () -> Unit,
  onSwitchCamera: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val latestPhoto = uiState.capturedPhotos.firstOrNull()
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = ObsidianSurfaceElevated,
      border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
      modifier =
        Modifier.size(52.dp)
          .clip(RoundedCornerShape(12.dp))
          .clickable(onClick = onOpenGallery)
          .testTag("gallery_button"),
    ) {
      if (latestPhoto != null) {
        AsyncImage(
          model = latestPhoto.uri,
          contentDescription = stringResource(R.string.cd_open_gallery),
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.Default.PhotoLibrary,
            contentDescription = stringResource(R.string.cd_open_gallery),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    val isContinuousMode = uiState.settings.shootingMode != ShootingMode.SINGLE
    val isRunning = uiState.isSessionActive
    val outerColor =
      when {
        isRunning -> SafetyCrimson
        isContinuousMode -> CineAmber
        else -> Color.White
      }

    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier.size(72.dp)
          .clip(CircleShape)
          .border(3.dp, outerColor, CircleShape)
          .clickable(onClick = onShutter)
          .testTag("shutter_button"),
    ) {
      if (isRunning) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = SafetyCrimson,
          modifier = Modifier.size(30.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              Icons.Default.Stop,
              contentDescription = "撮影停止",
              tint = Color.White,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      } else {
        Surface(
          shape = CircleShape,
          color = if (isContinuousMode) CineAmber else Color.White,
          modifier = Modifier.size(56.dp),
        ) {}
      }
    }

    Surface(
      shape = CircleShape,
      color = ObsidianSurfaceElevated,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.size(52.dp),
    ) {
      IconButton(
        onClick = onSwitchCamera,
        enabled = !uiState.isSessionActive,
        modifier = Modifier.fillMaxSize().testTag("switch_camera_button"),
      ) {
        Icon(
          Icons.Default.Cameraswitch,
          contentDescription = stringResource(R.string.cd_switch_camera),
          tint = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
private fun CameraPermissionScreen(onRequestCameraPermission: () -> Unit) {
  Box(
    modifier = Modifier.fillMaxSize().background(ObsidianBg).padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = ObsidianSurface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.width(400.dp),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Icon(
          Icons.Default.PhotoCamera,
          contentDescription = null,
          tint = CineAmber,
          modifier = Modifier.size(48.dp),
        )
        Text(
          text = stringResource(R.string.permission_camera_title),
          style = MaterialTheme.typography.headlineSmall,
        )
        Text(
          text = stringResource(R.string.permission_camera_desc),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Button(
          onClick = onRequestCameraPermission,
          colors = ButtonDefaults.buttonColors(containerColor = CineAmber, contentColor = ObsidianBg),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("grant_camera_button"),
        ) {
          Text(stringResource(R.string.permission_grant_camera), fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}
