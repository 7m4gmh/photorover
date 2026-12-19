package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.PointF
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.camera.ProCameraController
import com.example.data.SettingsPreferencesRepository
import com.example.exif.ExifMetadataWriter
import com.example.model.CameraHardwareCapabilities
import com.example.model.CameraSettingsState
import com.example.model.CapturedPhotoRecord
import com.example.model.ControlTab
import com.example.model.FocusMode
import com.example.model.IntervalBounds
import com.example.model.LiveCaptureMetrics
import com.example.model.OrientationLock
import com.example.model.SensorTelemetry
import com.example.model.ShootingMode
import com.example.model.SpeedRule
import com.example.model.WhiteBalanceMode
import com.example.model.defaultSpeedRules
import com.example.sensor.SensorTelemetryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CameraUiState(
  val settings: CameraSettingsState = CameraSettingsState(),
  val capabilities: CameraHardwareCapabilities = CameraHardwareCapabilities(),
  val liveMetrics: LiveCaptureMetrics = LiveCaptureMetrics(),
  val telemetry: SensorTelemetry = SensorTelemetry(),
  val isCameraReady: Boolean = false,
  val isSessionActive: Boolean = false,
  val isCaptureInFlight: Boolean = false,
  val sessionElapsedSeconds: Long = 0L,
  val sessionShotCount: Int = 0,
  val activeSpeedRule: SpeedRule? = null,
  val capturedPhotos: List<CapturedPhotoRecord> = emptyList(),
  val selectedTab: ControlTab? = ControlTab.EXPOSURE,
  val showGallerySheet: Boolean = false,
  val selectedPhotoForExif: CapturedPhotoRecord? = null,
  val shutterFlashToken: Long = 0L,
  val focusReticlePoint: PointF? = null,
  val statusMessage: String? = null,
)

private data class BurstFrameJob(
  val bitmap: Bitmap,
  val captureTimeMs: Long,
  val triggerReasonEn: String,
  val triggerReasonJa: String,
  val telemetry: SensorTelemetry,
  val settings: CameraSettingsState,
  val capabilities: CameraHardwareCapabilities,
  val liveMetrics: LiveCaptureMetrics,
)

class CameraViewModel(application: Application) : AndroidViewModel(application) {

  private val cameraController = ProCameraController(application)
  private val sensorManager = SensorTelemetryManager(application)
  private val settingsRepo = SettingsPreferencesRepository(application)

  private val _uiState = MutableStateFlow(CameraUiState())
  val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

  private var sessionJob: Job? = null
  private var burstWorkerJob: Job? = null
  private var lastBoundLifecycleOwner: LifecycleOwner? = null
  private var lastBoundPreviewView: PreviewView? = null
  private var lastTargetRotation: Int = 0

  @Volatile private var currentHighSpeedReasonEn: String = "BURST"
  @Volatile private var currentHighSpeedReasonJa: String = "連続"

  init {
    viewModelScope.launch {
      val saved = settingsRepo.settingsFlow.first()
      sensorManager.setSensitivityMultiplier(saved.speedSensitivityMultiplier)
      _uiState.update { it.copy(settings = saved) }
    }

    viewModelScope.launch {
      cameraController.capabilities.collect { caps ->
        _uiState.update { it.copy(capabilities = caps) }
      }
    }

    viewModelScope.launch {
      cameraController.liveMetrics.collect { metrics ->
        _uiState.update { it.copy(liveMetrics = metrics) }
      }
    }

    viewModelScope.launch {
      cameraController.isCameraReady.collect { ready ->
        _uiState.update { it.copy(isCameraReady = ready) }
      }
    }

    viewModelScope.launch {
      sensorManager.telemetry.collect { telemetry ->
        val currentSettings = _uiState.value.settings
        val matchedRule =
          findMatchingSpeedRule(telemetry.estimatedSpeedKmh, currentSettings.speedRules)
        _uiState.update { it.copy(telemetry = telemetry, activeSpeedRule = matchedRule) }
      }
    }
  }

  fun startSensors() {
    sensorManager.startSensors()
  }

  fun stopSensors() {
    sensorManager.stopSensors()
  }

  fun setLocationPermission(granted: Boolean) {
    sensorManager.startLocationUpdates(granted)
  }

  fun bindCamera(
    lifecycleOwner: LifecycleOwner,
    previewView: PreviewView,
    targetRotation: Int,
  ) {
    lastBoundLifecycleOwner = lifecycleOwner
    lastBoundPreviewView = previewView
    lastTargetRotation = targetRotation
    sensorManager.setDisplayRotation(targetRotation)
    cameraController.bindCamera(
      lifecycleOwner = lifecycleOwner,
      previewView = previewView,
      settings = _uiState.value.settings,
      targetRotation = targetRotation,
      onError = { msg -> setStatusMessage(msg) },
    )
  }

  fun updateTargetRotation(rotation: Int) {
    lastTargetRotation = rotation
    sensorManager.setDisplayRotation(rotation)
    cameraController.updateTargetRotation(rotation)
  }

  fun onTapToFocus(x: Float, y: Float) {
    if (_uiState.value.settings.focusMode == FocusMode.AUTO) {
      cameraController.tapToFocus(x, y)
      _uiState.update { it.copy(focusReticlePoint = PointF(x, y)) }
      viewModelScope.launch {
        delay(1200L)
        _uiState.update { it.copy(focusReticlePoint = null) }
      }
    }
  }

  fun selectTab(tab: ControlTab?) {
    _uiState.update { state ->
      state.copy(selectedTab = if (state.selectedTab == tab) null else tab)
    }
  }

  fun openGallery(open: Boolean) {
    _uiState.update {
      it.copy(
        showGallerySheet = open,
        selectedPhotoForExif = if (open) it.capturedPhotos.firstOrNull() else null,
      )
    }
  }

  fun selectPhotoForExif(record: CapturedPhotoRecord?) {
    _uiState.update { it.copy(selectedPhotoForExif = record) }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  fun setStatusMessage(msg: String) {
    _uiState.update { it.copy(statusMessage = msg) }
  }

  // --- Settings Updates ---

  fun setShootingMode(mode: ShootingMode) {
    if (_uiState.value.isSessionActive) stopActiveSession()
    updateSettings(applyToCamera = true) { it.copy(shootingMode = mode) }
  }

  fun setIntervalUs(intervalUs: Long) {
    val clamped =
      intervalUs.coerceIn(IntervalBounds.MIN_INTERVAL_US, IntervalBounds.MAX_INTERVAL_US)
    updateSettings(applyToCamera = true) { it.copy(intervalUs = clamped) }
  }

  fun setMaxDurationSeconds(seconds: Long) {
    updateSettings { it.copy(maxDurationSeconds = seconds.coerceAtLeast(0L)) }
  }

  fun setOrientationLock(lock: OrientationLock) {
    updateSettings { it.copy(orientationLock = lock) }
  }

  fun toggleOrientationLock() {
    val next =
      if (_uiState.value.settings.orientationLock == OrientationLock.PORTRAIT) {
        OrientationLock.LANDSCAPE
      } else {
        OrientationLock.PORTRAIT
      }
    setOrientationLock(next)
  }

  fun toggleCameraLens() {
    val nextBack = !_uiState.value.settings.useBackCamera
    updateSettings { it.copy(useBackCamera = nextBack) }
    val owner = lastBoundLifecycleOwner
    val pv = lastBoundPreviewView
    if (owner != null && pv != null) {
      bindCamera(owner, pv, lastTargetRotation)
    }
  }

  fun toggleGrid() {
    updateSettings { it.copy(showGrid = !it.showGrid) }
  }

  fun setExposureCompensation(index: Int) {
    val caps = _uiState.value.capabilities
    val clamped = index.coerceIn(caps.evRange.lower, caps.evRange.upper)
    updateSettings(applyToCamera = true) {
      it.copy(
        exposureCompensationIndex = clamped,
        isShutterManual = false,
        isIsoManual = false,
      )
    }
  }

  fun setShutterManual(manual: Boolean) {
    val liveNs = _uiState.value.liveMetrics.exposureTimeNs
    updateSettings(applyToCamera = true) { state ->
      state.copy(
        isShutterManual = manual,
        shutterSpeedNs = if (manual && liveNs != null) liveNs else state.shutterSpeedNs,
      )
    }
  }

  fun setShutterSpeedNs(ns: Long) {
    val caps = _uiState.value.capabilities
    val clamped = ns.coerceIn(caps.exposureTimeRangeNs.lower, caps.exposureTimeRangeNs.upper)
    updateSettings(applyToCamera = true) {
      it.copy(isShutterManual = true, shutterSpeedNs = clamped)
    }
  }

  fun setIsoManual(manual: Boolean) {
    val liveIso = _uiState.value.liveMetrics.iso
    updateSettings(applyToCamera = true) { state ->
      state.copy(
        isIsoManual = manual,
        isoValue = if (manual && liveIso != null) liveIso else state.isoValue,
      )
    }
  }

  fun setIsoValue(iso: Int) {
    val caps = _uiState.value.capabilities
    val clamped = iso.coerceIn(caps.isoRange.lower, caps.isoRange.upper)
    updateSettings(applyToCamera = true) {
      it.copy(isIsoManual = true, isoValue = clamped)
    }
  }

  fun setFocusMode(mode: FocusMode) {
    updateSettings(applyToCamera = true) { it.copy(focusMode = mode) }
  }

  fun setManualFocusNormalized(normalized: Float) {
    updateSettings(applyToCamera = true) {
      it.copy(
        focusMode = FocusMode.FIXED,
        manualFocusNormalized = normalized.coerceIn(0f, 1f),
      )
    }
  }

  fun setWhiteBalanceMode(mode: WhiteBalanceMode) {
    updateSettings(applyToCamera = true) { it.copy(whiteBalanceMode = mode) }
  }

  fun setSpeedSensitivityMultiplier(multiplier: Float) {
    val clamped = multiplier.coerceIn(0.4f, 2.5f)
    sensorManager.setSensitivityMultiplier(clamped)
    updateSettings { it.copy(speedSensitivityMultiplier = clamped) }
  }

  fun resetSpeedEstimate() {
    sensorManager.resetSpeedEstimate()
  }

  fun updateSpeedRule(updatedRule: SpeedRule) {
    updateSettings { state ->
      val updatedList =
        state.speedRules.map { if (it.id == updatedRule.id) updatedRule else it }
      state.copy(speedRules = updatedList)
    }
  }

  fun adjustSpeedBoundary(ruleIndex: Int, deltaKmh: Float) {
    val currentRules = _uiState.value.settings.speedRules
    if (ruleIndex < 0 || ruleIndex >= currentRules.size - 1) return
    val current = currentRules[ruleIndex]
    val next = currentRules[ruleIndex + 1]
    val curUpper = current.maxSpeedKmh ?: return
    val minAllowed = current.minSpeedKmh + 0.5f
    val maxAllowed = (next.maxSpeedKmh ?: 100f) - 0.5f
    val newBoundary = ((curUpper + deltaKmh) * 2f).toInt() / 2f
    val clamped = newBoundary.coerceIn(minAllowed, maxAllowed)

    val updated =
      currentRules.mapIndexed { idx, r ->
        when (idx) {
          ruleIndex -> r.copy(maxSpeedKmh = clamped)
          ruleIndex + 1 -> r.copy(minSpeedKmh = clamped)
          else -> r
        }
      }
    updateSettings { it.copy(speedRules = updated) }
  }

  fun resetDefaultSpeedRules() {
    updateSettings { it.copy(speedRules = defaultSpeedRules()) }
  }

  private fun updateSettings(
    applyToCamera: Boolean = false,
    transform: (CameraSettingsState) -> CameraSettingsState,
  ) {
    val newState = transform(_uiState.value.settings)
    _uiState.update {
      it.copy(
        settings = newState,
        activeSpeedRule =
          findMatchingSpeedRule(it.telemetry.estimatedSpeedKmh, newState.speedRules),
      )
    }
    if (applyToCamera) {
      cameraController.applySettings(newState)
    }
    viewModelScope.launch { settingsRepo.save(newState) }
  }

  // --- Shutter & Continuous / Speed-Triggered Sessions ---

  fun onShutterPressed() {
    val state = _uiState.value
    if (!state.isCameraReady) {
      setStatusMessage("カメラの準備中です")
      return
    }

    when (state.settings.shootingMode) {
      ShootingMode.SINGLE -> {
        if (!state.isCaptureInFlight) {
          viewModelScope.launch { captureSingleFrame("SINGLE", "単写") }
        }
      }
      ShootingMode.INTERVAL, ShootingMode.SPEED_TRIGGER -> {
        if (state.isSessionActive) {
          stopActiveSession()
        } else {
          startActiveSession(state.settings.shootingMode)
        }
      }
    }
  }

  private fun startActiveSession(mode: ShootingMode) {
    sessionJob?.cancel()
    burstWorkerJob?.cancel()
    cameraController.stopHighSpeedStream()

    val frameChannel =
      Channel<BurstFrameJob>(capacity = 24, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    burstWorkerJob =
      viewModelScope.launch(Dispatchers.IO) {
        for (job in frameChannel) {
          runCatching {
            val persisted =
              ExifMetadataWriter.stampTopMarginAndSaveToMediaStore(
                context = getApplication(),
                sourceBitmap = job.bitmap,
                captureTimeMs = job.captureTimeMs,
                triggerReasonEnglish = job.triggerReasonEn,
                triggerReasonJa = job.triggerReasonJa,
                telemetry = job.telemetry,
                settings = job.settings,
                capabilities = job.capabilities,
                liveMetrics = job.liveMetrics,
              )
            val record =
              CapturedPhotoRecord(
                uri = persisted.uri,
                displayName = persisted.displayName,
                timestampMs = job.captureTimeMs,
                triggerReason = job.triggerReasonJa,
                exifSummary = persisted.exifSummary,
              )
            _uiState.update { state ->
              state.copy(
                sessionShotCount =
                  if (state.isSessionActive) state.sessionShotCount + 1 else state.sessionShotCount,
                capturedPhotos = (listOf(record) + state.capturedPhotos).take(60),
                shutterFlashToken = job.captureTimeMs,
              )
            }
          }.onFailure { err ->
            setStatusMessage("保存エラー: ${err.message ?: "不明"}")
          }
        }
      }

    val sessionStartMs = System.currentTimeMillis()
    _uiState.update {
      it.copy(
        isSessionActive = true,
        sessionElapsedSeconds = 0L,
        sessionShotCount = 0,
        statusMessage =
          if (mode == ShootingMode.INTERVAL) "連続撮影を開始しました"
          else "速度連動撮影を開始しました",
      )
    }

    sessionJob =
      viewModelScope.launch {
        var lastCaptureAttemptNs = 0L
        var highSpeedActive = false

        try {
          while (isActive) {
            val nowMs = System.currentTimeMillis()
            val nowNs = System.nanoTime()
            val elapsedSec = (nowMs - sessionStartMs) / 1000L
            val currentSettings = _uiState.value.settings
            val maxSec = currentSettings.maxDurationSeconds

            if (maxSec > 0L && elapsedSec >= maxSec) {
              cameraController.stopHighSpeedStream()
              _uiState.update {
                it.copy(
                  sessionElapsedSeconds = maxSec,
                  isSessionActive = false,
                  statusMessage = "最大動作時間 (${formatDurationHms(maxSec)}) に達したため自動停止しました",
                )
              }
              break
            }

            _uiState.update { it.copy(sessionElapsedSeconds = elapsedSec) }

            val targetIntervalUs: Long?
            val reasonEn: String
            val reasonJa: String
            if (mode == ShootingMode.INTERVAL) {
              targetIntervalUs = currentSettings.intervalUs
              val enRate = IntervalBounds.formatIntervalEnglish(targetIntervalUs)
              val jaRate = IntervalBounds.formatIntervalCompact(targetIntervalUs)
              reasonEn = "INTERVAL ($enRate)"
              reasonJa = "連続 ($jaRate)"
            } else {
              val speed = _uiState.value.telemetry.estimatedSpeedKmh
              val rule = findMatchingSpeedRule(speed, currentSettings.speedRules)
              _uiState.update { it.copy(activeSpeedRule = rule) }
              if (rule == null || rule.isStandby || rule.intervalUs == null) {
                targetIntervalUs = null
                reasonEn = "STANDBY"
                reasonJa = "速度待機"
              } else {
                targetIntervalUs = rule.intervalUs
                val enRate = IntervalBounds.formatIntervalEnglish(targetIntervalUs)
                reasonEn = String.format("%.1fkm/h %s", speed, enRate)
                reasonJa = String.format("%.1fkm/h · %s", speed, rule.compactRateLabel())
              }
            }

            currentHighSpeedReasonEn = reasonEn
            currentHighSpeedReasonJa = reasonJa

            if (targetIntervalUs == null) {
              if (highSpeedActive) {
                cameraController.stopHighSpeedStream()
                highSpeedActive = false
              }
            } else if (targetIntervalUs < IntervalBounds.HIGH_SPEED_THRESHOLD_US) {
              // High-speed 5..60 fps via ImageAnalysis stream
              if (!highSpeedActive) {
                highSpeedActive = true
                cameraController.startHighSpeedStream(targetIntervalUs) { bmp, tsMs ->
                  val snap = _uiState.value
                  frameChannel.trySend(
                    BurstFrameJob(
                      bitmap = bmp,
                      captureTimeMs = tsMs,
                      triggerReasonEn = currentHighSpeedReasonEn,
                      triggerReasonJa = currentHighSpeedReasonJa,
                      telemetry = snap.telemetry,
                      settings = snap.settings,
                      capabilities = snap.capabilities,
                      liveMetrics = snap.liveMetrics,
                    )
                  )
                }
              } else {
                cameraController.updateHighSpeedInterval(targetIntervalUs)
              }
            } else {
              // Standard high-resolution still capture (<= 4 fps, up to 10s)
              if (highSpeedActive) {
                cameraController.stopHighSpeedStream()
                highSpeedActive = false
              }
              val intervalNs = targetIntervalUs * 1000L
              if (!_uiState.value.isCaptureInFlight &&
                (lastCaptureAttemptNs == 0L || nowNs - lastCaptureAttemptNs >= intervalNs)
              ) {
                lastCaptureAttemptNs = nowNs
                launch { captureSingleFrame(reasonEn, reasonJa) }
              }
            }

            delay(25L)
          }
        } finally {
          cameraController.stopHighSpeedStream()
          frameChannel.close()
        }
      }
  }

  fun stopActiveSession() {
    cameraController.stopHighSpeedStream()
    sessionJob?.cancel()
    sessionJob = null
    burstWorkerJob?.cancel()
    burstWorkerJob = null
    _uiState.update {
      it.copy(
        isSessionActive = false,
        statusMessage = "撮影を停止しました (${it.sessionShotCount}枚)",
      )
    }
  }

  private suspend fun captureSingleFrame(triggerReasonEn: String, triggerReasonJa: String) {
    if (_uiState.value.isCaptureInFlight) return
    _uiState.update { it.copy(isCaptureInFlight = true) }

    try {
      val captureTimeMs = System.currentTimeMillis()
      val telemetrySnapshot = _uiState.value.telemetry
      val settingsSnapshot = _uiState.value.settings
      val capsSnapshot = _uiState.value.capabilities
      val metricsSnapshot = _uiState.value.liveMetrics

      val bitmap = cameraController.captureStillBitmap()
      val persisted =
        withContext(Dispatchers.IO) {
          ExifMetadataWriter.stampTopMarginAndSaveToMediaStore(
            context = getApplication(),
            sourceBitmap = bitmap,
            captureTimeMs = captureTimeMs,
            triggerReasonEnglish = triggerReasonEn,
            triggerReasonJa = triggerReasonJa,
            telemetry = telemetrySnapshot,
            settings = settingsSnapshot,
            capabilities = capsSnapshot,
            liveMetrics = metricsSnapshot,
          )
        }

      val record =
        CapturedPhotoRecord(
          uri = persisted.uri,
          displayName = persisted.displayName,
          timestampMs = captureTimeMs,
          triggerReason = triggerReasonJa,
          exifSummary = persisted.exifSummary,
        )

      _uiState.update { state ->
        state.copy(
          sessionShotCount =
            if (state.isSessionActive) state.sessionShotCount + 1 else state.sessionShotCount,
          capturedPhotos = (listOf(record) + state.capturedPhotos).take(60),
          shutterFlashToken = captureTimeMs,
        )
      }
    } catch (t: Throwable) {
      setStatusMessage("撮影エラー: ${t.message ?: "保存に失敗しました"}")
    } finally {
      _uiState.update { it.copy(isCaptureInFlight = false) }
    }
  }

  fun buildExifCsvReport(): String {
    val photos = _uiState.value.capturedPhotos
    val header = "file_name,captured_at,trigger,coordinates,gps_accuracy,direction,exposure,sensor_speed"
    val rows =
      photos.map { rec ->
        listOf(
            rec.displayName,
            rec.exifSummary.capturedAtFormatted,
            rec.triggerReason,
            rec.exifSummary.coordinatesFormatted,
            rec.exifSummary.gpsAccuracyFormatted,
            rec.exifSummary.directionFormatted,
            rec.exifSummary.exposureFormatted,
            rec.exifSummary.speedSensorFormatted,
          )
          .joinToString(",") { cell -> "\"${cell.replace("\"", "\"\"")}\"" }
      }
    return (listOf(header) + rows).joinToString("\n")
  }

  private fun findMatchingSpeedRule(speedKmh: Float, rules: List<SpeedRule>): SpeedRule? {
    return rules.firstOrNull { it.matches(speedKmh) } ?: rules.lastOrNull()
  }

  override fun onCleared() {
    super.onCleared()
    sessionJob?.cancel()
    burstWorkerJob?.cancel()
    sensorManager.stopSensors()
    sensorManager.stopLocationUpdates()
    cameraController.shutdown()
  }

  companion object {
    fun formatDurationHms(totalSeconds: Long): String {
      val h = totalSeconds / 3600L
      val m = (totalSeconds % 3600L) / 60L
      val s = totalSeconds % 60L
      return String.format("%02d:%02d:%02d", h, m, s)
    }
  }
}
