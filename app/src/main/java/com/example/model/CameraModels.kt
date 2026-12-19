package com.example.model

import android.net.Uri
import android.util.Range
import android.util.Rational
import java.util.Locale
import kotlin.math.roundToInt

enum class ShootingMode {
  SINGLE,
  INTERVAL,
  SPEED_TRIGGER,
}

enum class OrientationLock {
  PORTRAIT,
  LANDSCAPE,
}

enum class FocusMode {
  AUTO,
  FIXED,
}

enum class WhiteBalanceMode {
  AUTO,
  LOCK_CURRENT,
  DAYLIGHT,
  CLOUDY,
  TUNGSTEN,
  FLUORESCENT,
}

enum class ControlTab {
  EXPOSURE,
  FOCUS_WB,
  CONTINUOUS_TIMER,
  SPEED_TRIGGER,
}

object IntervalBounds {
  const val MIN_INTERVAL_US: Long = 16_667L // 60 fps
  const val MAX_INTERVAL_US: Long = 10_000_000L // 10 seconds
  const val HIGH_SPEED_THRESHOLD_US: Long = 250_000L // < 250ms (5..60 fps) uses ImageAnalysis burst

  fun formatIntervalJa(intervalUs: Long?): String {
    if (intervalUs == null) return "待機（撮影停止）"
    return when {
      intervalUs < 1_000_000L -> {
        val fps = 1_000_000f / intervalUs.toFloat()
        val fpsRounded = fps.roundToInt()
        if (kotlin.math.abs(fps - fpsRounded) < 0.15f) {
          "${fpsRounded} fps (${String.format(Locale.US, "%.3f", intervalUs / 1_000_000f)}秒)"
        } else {
          String.format(Locale.US, "%.1f fps", fps)
        }
      }
      intervalUs % 1_000_000L == 0L -> "${intervalUs / 1_000_000L}秒ごと"
      else -> String.format(Locale.US, "%.1f秒ごと", intervalUs / 1_000_000f)
    }
  }

  fun formatIntervalCompact(intervalUs: Long?): String {
    if (intervalUs == null) return "待機"
    return when {
      intervalUs < 1_000_000L -> {
        val fps = 1_000_000f / intervalUs.toFloat()
        val fpsRounded = fps.roundToInt()
        if (kotlin.math.abs(fps - fpsRounded) < 0.15f) "${fpsRounded}fps"
        else String.format(Locale.US, "%.1ffps", fps)
      }
      intervalUs % 1_000_000L == 0L -> "${intervalUs / 1_000_000L}秒"
      else -> String.format(Locale.US, "%.1f秒", intervalUs / 1_000_000f)
    }
  }

  fun formatIntervalEnglish(intervalUs: Long?): String {
    if (intervalUs == null) return "STANDBY"
    return when {
      intervalUs < 1_000_000L -> {
        val fps = 1_000_000f / intervalUs.toFloat()
        val fpsRounded = fps.roundToInt()
        if (kotlin.math.abs(fps - fpsRounded) < 0.15f) "${fpsRounded}fps"
        else String.format(Locale.US, "%.1ffps", fps)
      }
      intervalUs % 1_000_000L == 0L -> "${intervalUs / 1_000_000L}s"
      else -> String.format(Locale.US, "%.1fs", intervalUs / 1_000_000f)
    }
  }
}

data class SpeedRule(
  val id: String,
  val label: String,
  val minSpeedKmh: Float,
  val maxSpeedKmh: Float?,
  val intervalUs: Long?,
  val isStandby: Boolean = false,
) {
  fun matches(speedKmh: Float): Boolean {
    val aboveMin = speedKmh >= minSpeedKmh
    val belowMax = maxSpeedKmh == null || speedKmh < maxSpeedKmh
    return aboveMin && belowMax
  }

  fun rateLabel(): String = if (isStandby || intervalUs == null) "待機" else IntervalBounds.formatIntervalJa(intervalUs)

  fun compactRateLabel(): String = if (isStandby || intervalUs == null) "待機" else IntervalBounds.formatIntervalCompact(intervalUs)
}

fun defaultSpeedRules(): List<SpeedRule> =
  listOf(
    SpeedRule(
      id = "standby",
      label = "停止 / 待機",
      minSpeedKmh = 0f,
      maxSpeedKmh = 0.5f,
      intervalUs = null,
      isStandby = true,
    ),
    SpeedRule(
      id = "slow",
      label = "低速歩行",
      minSpeedKmh = 0.5f,
      maxSpeedKmh = 4f,
      intervalUs = 1_000_000L, // 1s
      isStandby = false,
    ),
    SpeedRule(
      id = "medium",
      label = "早歩 / 走行",
      minSpeedKmh = 4f,
      maxSpeedKmh = 10f,
      intervalUs = 500_000L, // 2 fps
      isStandby = false,
    ),
    SpeedRule(
      id = "fast",
      label = "高速移動",
      minSpeedKmh = 10f,
      maxSpeedKmh = null,
      intervalUs = 100_000L, // 10 fps
      isStandby = false,
    ),
  )

data class CameraHardwareCapabilities(
  val evRange: Range<Int> = Range(-12, 12),
  val evStep: Rational = Rational(1, 3),
  val isoRange: Range<Int> = Range(100, 3200),
  val exposureTimeRangeNs: Range<Long> = Range(125_000L, 500_000_000L),
  val minimumFocusDistance: Float = 10f,
  val hasManualSensorControl: Boolean = true,
  val hasManualFocus: Boolean = true,
  val focalLengthMm: Float = 4.2f,
  val apertureFNumber: Float = 1.8f,
  val maxSupportedFps: Int = 30,
)

data class CameraSettingsState(
  val shootingMode: ShootingMode = ShootingMode.SINGLE,
  val intervalUs: Long = 1_000_000L, // 16_667us (60fps) .. 10_000_000us (10s)
  val maxDurationSeconds: Long = 0L, // 0 = unlimited
  val orientationLock: OrientationLock = OrientationLock.PORTRAIT,
  val exposureCompensationIndex: Int = 0,
  val isShutterManual: Boolean = true,
  val shutterSpeedNs: Long = 2_000_000L, // 1/500s
  val isIsoManual: Boolean = false,
  val isoValue: Int = 200,
  val focusMode: FocusMode = FocusMode.FIXED,
  val manualFocusNormalized: Float = 0f, // 0.0 = infinity, 1.0 = closest
  val whiteBalanceMode: WhiteBalanceMode = WhiteBalanceMode.AUTO,
  val useBackCamera: Boolean = true,
  val showGrid: Boolean = true,
  val speedRules: List<SpeedRule> = defaultSpeedRules(),
  val speedSensitivityMultiplier: Float = 1.0f,
)

data class SensorTelemetry(
  val accelX: Float = 0f,
  val accelY: Float = 0f,
  val accelZ: Float = 0f,
  val linearAccelMagnitude: Float = 0f,
  val estimatedSpeedKmh: Float = 0f,
  val azimuthDeg: Float = 0f,
  val trueAzimuthDeg: Float? = null,
  val pitchDeg: Float = 0f,
  val rollDeg: Float = 0f,
  val gravityX: Float? = null,
  val gravityY: Float? = null,
  val gravityZ: Float? = null,
  val gyroX: Float? = null,
  val gyroY: Float? = null,
  val gyroZ: Float? = null,
  val pressureHpa: Float? = null,
  val lightLux: Float? = null,
  val latitude: Double? = null,
  val longitude: Double? = null,
  val altitudeMeters: Double? = null,
  val horizontalAccuracyMeters: Float? = null,
  val gpsSpeedKmh: Float? = null,
  val gpsBearingDeg: Float? = null,
  val locationTimestampMs: Long? = null,
  val locationProvider: String? = null,
  val hasLocationPermission: Boolean = false,
  val hasAccelerometer: Boolean = true,
  val hasGyroscope: Boolean = false,
  val hasBarometer: Boolean = false,
  val hasLightSensor: Boolean = false,
) {
  val effectiveCompassDeg: Float
    get() = trueAzimuthDeg ?: azimuthDeg

  val isTrueNorth: Boolean
    get() = trueAzimuthDeg != null
}

data class LiveCaptureMetrics(
  val exposureTimeNs: Long? = null,
  val iso: Int? = null,
  val aperture: Float? = null,
  val focalLengthMm: Float? = null,
  val focusDistanceDiopters: Float? = null,
  val afState: Int? = null,
  val aeState: Int? = null,
  val awbState: Int? = null,
)

data class ExifField(val label: String, val value: String)

data class ExifSummary(
  val capturedAtFormatted: String,
  val coordinatesFormatted: String,
  val gpsAccuracyFormatted: String,
  val directionFormatted: String,
  val exposureFormatted: String,
  val speedSensorFormatted: String,
  val allFields: List<ExifField>,
)

data class CapturedPhotoRecord(
  val uri: Uri,
  val displayName: String,
  val timestampMs: Long,
  val triggerReason: String,
  val exifSummary: ExifSummary,
)
