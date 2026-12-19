package com.example.sensor

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.location.Location
import android.os.Looper
import android.view.Display
import android.view.Surface
import com.example.model.SensorTelemetry
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Collects real-time hardware sensor telemetry (linear accelerometer, tilt/rotation, gyroscope,
 * gravity, barometer, light, and fused GPS location) to drive speed-triggered shutter capture
 * and comprehensive EXIF / top-margin telemetry stamping.
 */
class SensorTelemetryManager(private val context: Context) : SensorEventListener {

  private val sensorManager =
    context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  private val displayManager =
    context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
  private val fusedLocationClient: FusedLocationProviderClient =
    LocationServices.getFusedLocationProviderClient(context)

  private val linearAccelSensor: Sensor? =
    sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
  private val rawAccelSensor: Sensor? =
    sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
  private val rotationVectorSensor: Sensor? =
    sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
  private val magneticSensor: Sensor? =
    sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
  private val gyroSensor: Sensor? =
    sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
  private val gravitySensor: Sensor? =
    sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
  private val pressureSensor: Sensor? =
    sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
  private val lightSensor: Sensor? =
    sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

  private val _telemetry =
    MutableStateFlow(
      SensorTelemetry(
        hasAccelerometer = linearAccelSensor != null || rawAccelSensor != null,
        hasGyroscope = gyroSensor != null,
        hasBarometer = pressureSensor != null,
        hasLightSensor = lightSensor != null,
      )
    )
  val telemetry: StateFlow<SensorTelemetry> = _telemetry.asStateFlow()

  private var sensitivityMultiplier: Float = 1.0f
  @Volatile private var explicitDisplayRotation: Int? = null
  private var isSensorsRunning = false
  private var isLocationRunning = false

  // Gravity & linear accel filtering
  private val gravity = FloatArray(3)
  private var hasGravityInitialized = false
  private val accelReading = FloatArray(3)
  private val magnetReading = FloatArray(3)
  private var hasAccelForCompass = false
  private var hasMagnetForCompass = false

  // Speed integration state (m/s) with Zero-Velocity Update (ZUPT)
  private var lastAccelTimestampNs: Long = 0L
  private var estimatedVelocityMs: Float = 0f
  private var filteredAccelMag: Float = 0f
  private var stationaryDurationNs: Long = 0L

  // Rotation matrices
  private val rotationMatrix = FloatArray(9)
  private val remappedRotationMatrix = FloatArray(9)
  private val orientationAngles = FloatArray(3)

  private var latestLocation: Location? = null

  private val locationCallback =
    object : LocationCallback() {
      override fun onLocationResult(result: LocationResult) {
        val location = result.lastLocation ?: return
        latestLocation = location
        updateTelemetryFromLocation(location)
      }
    }

  fun setSensitivityMultiplier(multiplier: Float) {
    sensitivityMultiplier = multiplier.coerceIn(0.4f, 2.5f)
  }

  fun setDisplayRotation(rotation: Int) {
    explicitDisplayRotation = rotation
  }

  fun startSensors() {
    if (isSensorsRunning) return
    isSensorsRunning = true
    lastAccelTimestampNs = 0L
    stationaryDurationNs = 0L

    linearAccelSensor?.let {
      sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
    }
    rawAccelSensor?.let {
      sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
    }
    if (rotationVectorSensor != null) {
      sensorManager.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_UI)
    } else {
      magneticSensor?.let {
        sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
      }
    }
    gyroSensor?.let {
      sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
    }
    gravitySensor?.let {
      sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
    }
    pressureSensor?.let {
      sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
    }
    lightSensor?.let {
      sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
    }
  }

  fun stopSensors() {
    if (!isSensorsRunning) return
    isSensorsRunning = false
    sensorManager.unregisterListener(this)
  }

  @SuppressLint("MissingPermission")
  fun startLocationUpdates(hasPermission: Boolean) {
    _telemetry.update { it.copy(hasLocationPermission = hasPermission) }
    if (!hasPermission) {
      stopLocationUpdates()
      return
    }
    if (isLocationRunning) return
    isLocationRunning = true

    val request =
      LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
        .setMinUpdateIntervalMillis(500L)
        .setWaitForAccurateLocation(false)
        .build()

    fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
      if (loc != null) {
        latestLocation = loc
        updateTelemetryFromLocation(loc)
      }
    }

    fusedLocationClient.requestLocationUpdates(
      request,
      locationCallback,
      Looper.getMainLooper(),
    )
  }

  fun stopLocationUpdates() {
    if (!isLocationRunning) return
    isLocationRunning = false
    fusedLocationClient.removeLocationUpdates(locationCallback)
  }

  fun resetSpeedEstimate() {
    estimatedVelocityMs = 0f
    filteredAccelMag = 0f
    stationaryDurationNs = 0L
    _telemetry.update { it.copy(estimatedSpeedKmh = 0f) }
  }

  private fun updateTelemetryFromLocation(location: Location) {
    val trueAzimuth =
      computeTrueNorth(
        magneticAzimuth = _telemetry.value.azimuthDeg,
        location = location,
      )
    val gpsSpeedKmh = if (location.hasSpeed()) location.speed * 3.6f else null
    val gpsBearing = if (location.hasBearing()) location.bearing else null
    val altitude = if (location.hasAltitude()) location.altitude else null
    val accuracy = if (location.hasAccuracy()) location.accuracy else null

    _telemetry.update {
      it.copy(
        latitude = location.latitude,
        longitude = location.longitude,
        altitudeMeters = altitude,
        horizontalAccuracyMeters = accuracy,
        gpsSpeedKmh = gpsSpeedKmh,
        gpsBearingDeg = gpsBearing,
        locationTimestampMs = location.time,
        locationProvider = location.provider,
        trueAzimuthDeg = trueAzimuth,
      )
    }
  }

  override fun onSensorChanged(event: SensorEvent) {
    when (event.sensor.type) {
      Sensor.TYPE_LINEAR_ACCELERATION -> {
        processLinearAcceleration(
          ax = event.values[0],
          ay = event.values[1],
          az = event.values[2],
          timestampNs = event.timestamp,
        )
      }
      Sensor.TYPE_ACCELEROMETER -> {
        System.arraycopy(event.values, 0, accelReading, 0, 3)
        hasAccelForCompass = true

        if (linearAccelSensor == null) {
          val alpha = 0.82f
          if (!hasGravityInitialized) {
            gravity[0] = event.values[0]
            gravity[1] = event.values[1]
            gravity[2] = event.values[2]
            hasGravityInitialized = true
          } else {
            gravity[0] = alpha * gravity[0] + (1f - alpha) * event.values[0]
            gravity[1] = alpha * gravity[1] + (1f - alpha) * event.values[1]
            gravity[2] = alpha * gravity[2] + (1f - alpha) * event.values[2]
          }
          processLinearAcceleration(
            ax = event.values[0] - gravity[0],
            ay = event.values[1] - gravity[1],
            az = event.values[2] - gravity[2],
            timestampNs = event.timestamp,
          )
        }

        if (rotationVectorSensor == null && hasMagnetForCompass) {
          if (SensorManager.getRotationMatrix(rotationMatrix, null, accelReading, magnetReading)) {
            updateOrientationFromRotationMatrix()
          }
        }
      }
      Sensor.TYPE_MAGNETIC_FIELD -> {
        System.arraycopy(event.values, 0, magnetReading, 0, 3)
        hasMagnetForCompass = true
        if (rotationVectorSensor == null && hasAccelForCompass) {
          if (SensorManager.getRotationMatrix(rotationMatrix, null, accelReading, magnetReading)) {
            updateOrientationFromRotationMatrix()
          }
        }
      }
      Sensor.TYPE_ROTATION_VECTOR -> {
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        updateOrientationFromRotationMatrix()
      }
      Sensor.TYPE_GYROSCOPE -> {
        val gx = event.values[0]
        val gy = event.values[1]
        val gz = event.values[2]
        _telemetry.update { it.copy(gyroX = gx, gyroY = gy, gyroZ = gz) }
      }
      Sensor.TYPE_GRAVITY -> {
        val gx = event.values[0]
        val gy = event.values[1]
        val gz = event.values[2]
        _telemetry.update { it.copy(gravityX = gx, gravityY = gy, gravityZ = gz) }
      }
      Sensor.TYPE_PRESSURE -> {
        val hpa = event.values[0]
        _telemetry.update { it.copy(pressureHpa = hpa) }
      }
      Sensor.TYPE_LIGHT -> {
        val lux = event.values[0]
        _telemetry.update { it.copy(lightLux = lux) }
      }
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

  private fun processLinearAcceleration(
    ax: Float,
    ay: Float,
    az: Float,
    timestampNs: Long,
  ) {
    val rawMag = sqrt(ax * ax + ay * ay + az * az)
    filteredAccelMag = 0.72f * filteredAccelMag + 0.28f * rawMag

    if (lastAccelTimestampNs == 0L) {
      lastAccelTimestampNs = timestampNs
      return
    }

    val dtSec = ((timestampNs - lastAccelTimestampNs) / 1_000_000_000.0f).coerceIn(0.002f, 0.25f)
    lastAccelTimestampNs = timestampNs

    val noiseThreshold = 0.24f
    val stationaryThreshold = 0.36f

    if (filteredAccelMag < stationaryThreshold) {
      stationaryDurationNs += (dtSec * 1_000_000_000L).toLong()
      val decayFactor = if (stationaryDurationNs > 600_000_000L) 0.75f else 0.94f
      estimatedVelocityMs *= decayFactor
      if (estimatedVelocityMs < 0.08f) {
        estimatedVelocityMs = 0f
      }
    } else {
      stationaryDurationNs = 0L
      val netAccel = (filteredAccelMag - noiseThreshold).coerceAtLeast(0f)
      estimatedVelocityMs =
        (estimatedVelocityMs * 0.985f + netAccel * dtSec * 1.45f).coerceIn(0f, 45f)
    }

    val speedKmh =
      if (estimatedVelocityMs < 0.08f) 0f
      else (estimatedVelocityMs * 3.6f * sensitivityMultiplier).coerceIn(0f, 160f)

    _telemetry.update {
      it.copy(
        accelX = ax,
        accelY = ay,
        accelZ = az,
        linearAccelMagnitude = filteredAccelMag,
        estimatedSpeedKmh = speedKmh,
      )
    }
  }

  private fun updateOrientationFromRotationMatrix() {
    val rotation = getDisplayRotationCompat()
    val (axisX, axisY) =
      when (rotation) {
        Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
        Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
        Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
        else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
      }

    val remapped =
      SensorManager.remapCoordinateSystem(
        rotationMatrix,
        axisX,
        axisY,
        remappedRotationMatrix,
      )
    val matrixToUse = if (remapped) remappedRotationMatrix else rotationMatrix
    SensorManager.getOrientation(matrixToUse, orientationAngles)

    val rawAzimuthDeg = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
    val normalizedAzimuth = ((rawAzimuthDeg % 360f) + 360f) % 360f
    val pitchDeg = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
    val rollDeg = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()

    val cameraAzimuth =
      if (abs(pitchDeg) > 45f) {
        val uprightMatrix = FloatArray(9)
        val ok =
          SensorManager.remapCoordinateSystem(
            matrixToUse,
            SensorManager.AXIS_X,
            SensorManager.AXIS_Z,
            uprightMatrix,
          )
        if (ok) {
          val uprightAngles = FloatArray(3)
          SensorManager.getOrientation(uprightMatrix, uprightAngles)
          val deg = Math.toDegrees(uprightAngles[0].toDouble()).toFloat()
          ((deg % 360f) + 360f) % 360f
        } else {
          normalizedAzimuth
        }
      } else {
        normalizedAzimuth
      }

    val trueNorth = computeTrueNorth(cameraAzimuth, latestLocation)

    _telemetry.update {
      it.copy(
        azimuthDeg = cameraAzimuth,
        trueAzimuthDeg = trueNorth,
        pitchDeg = pitchDeg,
        rollDeg = rollDeg,
      )
    }
  }

  private fun computeTrueNorth(magneticAzimuth: Float, location: Location?): Float? {
    if (location == null) return null
    val field =
      GeomagneticField(
        location.latitude.toFloat(),
        location.longitude.toFloat(),
        (if (location.hasAltitude()) location.altitude.toFloat() else 0f),
        System.currentTimeMillis(),
      )
    return (((magneticAzimuth + field.declination) % 360f) + 360f) % 360f
  }

  private fun getDisplayRotationCompat(): Int {
    explicitDisplayRotation?.let { return it }
    return runCatching {
      displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
    }.getOrNull() ?: Surface.ROTATION_0
  }

  companion object {
    fun formatCardinalDirection(degrees: Float): String {
      val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
      val idx = (((degrees + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
      return dirs[idx]
    }
  }
}
