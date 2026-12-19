package com.example.exif

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.example.model.CameraHardwareCapabilities
import com.example.model.CameraSettingsState
import com.example.model.ExifField
import com.example.model.ExifSummary
import com.example.model.FocusMode
import com.example.model.LiveCaptureMetrics
import com.example.model.SensorTelemetry
import com.example.model.WhiteBalanceMode
import com.example.sensor.SensorTelemetryManager
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * 1. Prepends a solid black top margin with crisp white Roman-alphabet (English) telemetry text
 *    for all sensor fields that cannot be natively represented in standard EXIF tags (tilt, accel,
 *    gyro, gravity, barometer, light, speed).
 * 2. Writes complete EXIF + XMP metadata (GPS, accuracy, compass bearing, sub-second time,
 *    exposure/ISO/optics, tilt/sensor XMP packet) before publishing to MediaStore.
 */
object ExifMetadataWriter {

  data class PersistResult(
    val uri: Uri,
    val displayName: String,
    val exifSummary: ExifSummary,
  )

  fun stampTopMarginAndSaveToMediaStore(
    context: Context,
    sourceBitmap: Bitmap,
    captureTimeMs: Long,
    triggerReasonEnglish: String,
    triggerReasonJa: String,
    telemetry: SensorTelemetry,
    settings: CameraSettingsState,
    capabilities: CameraHardwareCapabilities,
    liveMetrics: LiveCaptureMetrics,
  ): PersistResult {
    val date = Date(captureTimeMs)
    val localTz = TimeZone.getDefault()

    val exifDateTimeFormat =
      SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply { timeZone = localTz }
    val bannerDateFormat =
      SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = localTz }
    val subSecFormat = SimpleDateFormat("SSS", Locale.US).apply { timeZone = localTz }
    val offsetFormat = SimpleDateFormat("XXX", Locale.US).apply { timeZone = localTz }
    val fileStampFormat =
      SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).apply { timeZone = localTz }
    val utcDateFormat =
      SimpleDateFormat("yyyy:MM:dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    val utcTimeFormat =
      SimpleDateFormat("HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    val exifDateStr = exifDateTimeFormat.format(date)
    val bannerDateStr = bannerDateFormat.format(date)
    val subSecStr = subSecFormat.format(date)
    val offsetStr = offsetFormat.format(date).let { if (it == "Z") "+00:00" else it }
    val displayName = "GS_${fileStampFormat.format(date)}.jpg"

    val effectiveExposureNs =
      liveMetrics.exposureTimeNs ?: if (settings.isShutterManual) settings.shutterSpeedNs else null
    val effectiveIso = liveMetrics.iso ?: if (settings.isIsoManual) settings.isoValue else null
    val aperture = liveMetrics.aperture ?: capabilities.apertureFNumber
    val focalLen = liveMetrics.focalLengthMm ?: capabilities.focalLengthMm
    val evValue =
      settings.exposureCompensationIndex.toDouble() * capabilities.evStep.toDouble()

    // Build English-only Roman-alphabet banner lines for the top black margin
    val bannerLines =
      buildTopMarginLines(
        bannerDateStr = bannerDateStr,
        subSecStr = subSecStr,
        offsetStr = offsetStr,
        triggerReasonEnglish = triggerReasonEnglish,
        telemetry = telemetry,
        effectiveExposureNs = effectiveExposureNs,
        effectiveIso = effectiveIso,
        evValue = evValue,
      )

    val stampedBitmap = prependBlackTelemetryMargin(sourceBitmap, bannerLines)
    val finalWidth = stampedBitmap.width
    val finalHeight = stampedBitmap.height

    val tempFile = File.createTempFile("gs_out_", ".jpg", context.cacheDir)
    try {
      FileOutputStream(tempFile).use { fos ->
        stampedBitmap.compress(Bitmap.CompressFormat.JPEG, 93, fos)
      }
    } finally {
      if (stampedBitmap !== sourceBitmap) {
        stampedBitmap.recycle()
      }
      sourceBitmap.recycle()
    }

    val exif = ExifInterface(tempFile.absolutePath)

    // 1. Dimensions & orientation
    exif.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, finalWidth.toString())
    exif.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, finalHeight.toString())
    exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())

    // 2. Exact date/time + subsecond + timezone offset
    exif.setAttribute(ExifInterface.TAG_DATETIME, exifDateStr)
    exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifDateStr)
    exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, exifDateStr)
    exif.setAttribute(ExifInterface.TAG_SUBSEC_TIME, subSecStr)
    exif.setAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, subSecStr)
    exif.setAttribute(ExifInterface.TAG_SUBSEC_TIME_DIGITIZED, subSecStr)
    exif.setAttribute(ExifInterface.TAG_OFFSET_TIME, offsetStr)
    exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, offsetStr)
    exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_DIGITIZED, offsetStr)

    // 3. Device Make / Model / Software
    exif.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER)
    exif.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
    exif.setAttribute(ExifInterface.TAG_SOFTWARE, "GeoShutter Android ${Build.VERSION.RELEASE}")

    // 4. GPS Location, Altitude, Horizontal Positioning Error (Accuracy), Speed, Track, UTC timestamp
    val lat = telemetry.latitude
    val lon = telemetry.longitude
    if (lat != null && lon != null) {
      exif.setLatLong(lat, lon)
      telemetry.altitudeMeters?.let { alt -> exif.setAltitude(alt) }
      telemetry.horizontalAccuracyMeters?.let { acc ->
        exif.setAttribute(
          ExifInterface.TAG_GPS_H_POSITIONING_ERROR,
          toPositiveRational(acc.toDouble(), 100),
        )
        exif.setAttribute(
          ExifInterface.TAG_GPS_DOP,
          toPositiveRational((acc / 5.0).coerceAtLeast(0.1), 100),
        )
      }
      val gpsDate = Date(telemetry.locationTimestampMs ?: captureTimeMs)
      exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, utcDateFormat.format(gpsDate))
      exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, utcTimeFormat.format(gpsDate))
      exif.setAttribute(
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        telemetry.locationProvider?.uppercase(Locale.US) ?: "FUSED",
      )
      telemetry.gpsBearingDeg?.let { bearing ->
        exif.setAttribute(ExifInterface.TAG_GPS_TRACK_REF, "T")
        exif.setAttribute(ExifInterface.TAG_GPS_TRACK, toPositiveRational(bearing.toDouble(), 100))
      }
    }

    val speedToTag = telemetry.gpsSpeedKmh ?: telemetry.estimatedSpeedKmh
    exif.setAttribute(ExifInterface.TAG_GPS_SPEED_REF, "K")
    exif.setAttribute(ExifInterface.TAG_GPS_SPEED, toPositiveRational(speedToTag.toDouble(), 100))

    // 5. Compass / Image Direction
    val compassDeg = telemetry.effectiveCompassDeg
    exif.setAttribute(
      ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
      if (telemetry.isTrueNorth) "T" else "M",
    )
    exif.setAttribute(
      ExifInterface.TAG_GPS_IMG_DIRECTION,
      toPositiveRational(compassDeg.toDouble(), 100),
    )

    // 6. Camera Exposure / ISO / Aperture / Focal Length / Focus / WB
    if (effectiveExposureNs != null && effectiveExposureNs > 0L) {
      val seconds = effectiveExposureNs / 1_000_000_000.0
      exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, String.format(Locale.US, "%.6f", seconds))
    }
    if (effectiveIso != null && effectiveIso > 0) {
      exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, effectiveIso.toString())
    }
    exif.setAttribute(ExifInterface.TAG_F_NUMBER, toPositiveRational(aperture.toDouble(), 100))
    exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, toPositiveRational(focalLen.toDouble(), 100))
    exif.setAttribute(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, toSignedRational(evValue, 100))

    val isManualExposure = settings.isShutterManual || settings.isIsoManual
    exif.setAttribute(
      ExifInterface.TAG_EXPOSURE_MODE,
      if (isManualExposure) {
        ExifInterface.EXPOSURE_MODE_MANUAL.toString()
      } else {
        ExifInterface.EXPOSURE_MODE_AUTO.toString()
      },
    )
    exif.setAttribute(
      ExifInterface.TAG_WHITE_BALANCE,
      if (settings.whiteBalanceMode == WhiteBalanceMode.AUTO) {
        ExifInterface.WHITE_BALANCE_AUTO.toString()
      } else {
        ExifInterface.WHITE_BALANCE_MANUAL.toString()
      },
    )

    val focusDiopters =
      liveMetrics.focusDistanceDiopters
        ?: if (settings.focusMode == FocusMode.FIXED) {
          settings.manualFocusNormalized * capabilities.minimumFocusDistance
        } else null
    if (focusDiopters != null && focusDiopters > 0.01f) {
      val meters = (1.0 / focusDiopters.toDouble()).coerceIn(0.05, 500.0)
      exif.setAttribute(ExifInterface.TAG_SUBJECT_DISTANCE, toPositiveRational(meters, 100))
    }

    // 7. Device Tilt (Pitch/Roll/Azimuth) + Extended Sensors in XMP & UserComment
    val xmpPacket = buildSensorXmpPacket(captureTimeMs, triggerReasonEnglish, telemetry)
    exif.setAttribute(ExifInterface.TAG_XMP, xmpPacket)

    val telemetryComment = buildString {
      append("GeoShutter|trigger=").append(triggerReasonEnglish)
      append("|epochMs=").append(captureTimeMs)
      append("|pitchDeg=").append(String.format(Locale.US, "%.2f", telemetry.pitchDeg))
      append("|rollDeg=").append(String.format(Locale.US, "%.2f", telemetry.rollDeg))
      append("|azimuthDeg=").append(String.format(Locale.US, "%.1f", compassDeg))
        .append(if (telemetry.isTrueNorth) "T" else "M")
      append("|accelSpeedKmh=").append(String.format(Locale.US, "%.2f", telemetry.estimatedSpeedKmh))
      append("|accelMag=").append(String.format(Locale.US, "%.3f", telemetry.linearAccelMagnitude))
      append("|accelXYZ=").append(
        String.format(Locale.US, "%.3f,%.3f,%.3f", telemetry.accelX, telemetry.accelY, telemetry.accelZ)
      )
      if (telemetry.gyroX != null && telemetry.gyroY != null && telemetry.gyroZ != null) {
        append("|gyroXYZ=").append(
          String.format(Locale.US, "%.3f,%.3f,%.3f", telemetry.gyroX, telemetry.gyroY, telemetry.gyroZ)
        )
      }
      if (telemetry.gravityX != null && telemetry.gravityY != null && telemetry.gravityZ != null) {
        append("|gravityXYZ=").append(
          String.format(Locale.US, "%.3f,%.3f,%.3f", telemetry.gravityX, telemetry.gravityY, telemetry.gravityZ)
        )
      }
      telemetry.pressureHpa?.let { append("|pressureHpa=").append(String.format(Locale.US, "%.2f", it)) }
      telemetry.lightLux?.let { append("|lightLux=").append(String.format(Locale.US, "%.1f", it)) }
      telemetry.horizontalAccuracyMeters?.let { append("|gpsAccM=").append(String.format(Locale.US, "%.2f", it)) }
      telemetry.gpsSpeedKmh?.let { append("|gpsSpeedKmh=").append(String.format(Locale.US, "%.2f", it)) }
    }
    exif.setAttribute(ExifInterface.TAG_USER_COMMENT, telemetryComment)
    exif.setAttribute(
      ExifInterface.TAG_IMAGE_DESCRIPTION,
      "GeoShutter [$triggerReasonEnglish] Pitch=${String.format(Locale.US, "%.1f", telemetry.pitchDeg)}deg Roll=${String.format(Locale.US, "%.1f", telemetry.rollDeg)}deg",
    )

    exif.saveAttributes()

    // Publish to MediaStore Pictures/GeoShutter
    val resolver = context.contentResolver
    val contentValues =
      ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.DATE_TAKEN, captureTimeMs)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/GeoShutter")
          put(MediaStore.Images.Media.IS_PENDING, 1)
        }
      }

    val uri =
      resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
        ?: throw IllegalStateException("MediaStore URI creation failed")

    resolver.openOutputStream(uri)?.use { out ->
      tempFile.inputStream().use { input -> input.copyTo(out) }
    } ?: throw IllegalStateException("Unable to open MediaStore output stream")

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val publishValues = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
      resolver.update(uri, publishValues, null, null)
    }

    val summary =
      buildSummary(
        exif = exif,
        displayTime = "$exifDateStr.$subSecStr ($offsetStr)",
        telemetry = telemetry,
        effectiveExposureNs = effectiveExposureNs,
        effectiveIso = effectiveIso,
        aperture = aperture,
        focalLen = focalLen,
        evValue = evValue,
        triggerReason = triggerReasonJa,
      )

    tempFile.delete()
    return PersistResult(uri = uri, displayName = displayName, exifSummary = summary)
  }

  fun buildTopMarginLines(
    bannerDateStr: String,
    subSecStr: String,
    offsetStr: String,
    triggerReasonEnglish: String,
    telemetry: SensorTelemetry,
    effectiveExposureNs: Long?,
    effectiveIso: Int?,
    evValue: Double,
  ): List<String> {
    val ssText = formatShutterSpeed(effectiveExposureNs)
    val isoText = effectiveIso?.let { "ISO $it" } ?: "ISO AUTO"
    val evText = String.format(Locale.US, "%+.1fEV", evValue)

    val line1 =
      "TIME: $bannerDateStr.$subSecStr $offsetStr | MODE: $triggerReasonEnglish | $ssText $isoText $evText"

    val lat = telemetry.latitude
    val lon = telemetry.longitude
    val gpsPart =
      if (lat != null && lon != null) {
        val accPart = telemetry.horizontalAccuracyMeters?.let { String.format(Locale.US, " (+/-%.1fm)", it) } ?: ""
        val altPart = telemetry.altitudeMeters?.let { String.format(Locale.US, " ALT:%.1fm", it) } ?: ""
        String.format(Locale.US, "GPS: %.6f,%.6f%s%s", lat, lon, accPart, altPart)
      } else {
        "GPS: NO FIX"
      }
    val compass = telemetry.effectiveCompassDeg
    val cardinal = SensorTelemetryManager.formatCardinalDirection(compass)
    val dirRef = if (telemetry.isTrueNorth) "T" else "M"
    val line2 =
      "$gpsPart | HDG: ${String.format(Locale.US, "%.1fdeg", compass)} $cardinal ($dirRef)"

    val line3 =
      String.format(
        Locale.US,
        "TILT Pitch:%+.1fdeg Roll:%+.1fdeg | ACCEL:%.2f m/s2 (X:%+.2f Y:%+.2f Z:%+.2f) | SPD:%.1f km/h",
        telemetry.pitchDeg,
        telemetry.rollDeg,
        telemetry.linearAccelMagnitude,
        telemetry.accelX,
        telemetry.accelY,
        telemetry.accelZ,
        telemetry.estimatedSpeedKmh,
      )

    val extraParts = buildList {
      if (telemetry.gyroX != null && telemetry.gyroY != null && telemetry.gyroZ != null) {
        add(
          String.format(
            Locale.US,
            "GYRO:%+.2f,%+.2f,%+.2f rad/s",
            telemetry.gyroX,
            telemetry.gyroY,
            telemetry.gyroZ,
          )
        )
      }
      if (telemetry.gravityX != null && telemetry.gravityY != null && telemetry.gravityZ != null) {
        add(
          String.format(
            Locale.US,
            "GRAV:%+.2f,%+.2f,%+.2f",
            telemetry.gravityX,
            telemetry.gravityY,
            telemetry.gravityZ,
          )
        )
      }
      telemetry.pressureHpa?.let { add(String.format(Locale.US, "BARO:%.1f hPa", it)) }
      telemetry.lightLux?.let { add(String.format(Locale.US, "LIGHT:%.0f lx", it)) }
      telemetry.gpsSpeedKmh?.let { add(String.format(Locale.US, "GPS_SPD:%.1f km/h", it)) }
    }

    return if (extraParts.isNotEmpty()) {
      listOf(line1, line2, line3, extraParts.joinToString(" | "))
    } else {
      listOf(line1, line2, line3)
    }
  }

  /**
   * Prepends a pure black margin at the top of the image and draws white ASCII/Roman text lines
   * without covering any pixels of the captured photo.
   */
  fun prependBlackTelemetryMargin(source: Bitmap, lines: List<String>): Bitmap {
    val width = source.width.coerceAtLeast(320)
    val baseFontSize = (width * 0.019f).coerceIn(13f, 44f)

    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.MONOSPACE
        textSize = baseFontSize
      }

    val horizontalPad = (width * 0.016f).coerceAtLeast(12f)
    val maxTextWidth = width - horizontalPad * 2f

    // Shrink font slightly if any telemetry line is wider than the image width
    val widestLine = lines.maxOfOrNull { paint.measureText(it) } ?: 0f
    if (widestLine > maxTextWidth && widestLine > 0f) {
      paint.textSize = (baseFontSize * (maxTextWidth / widestLine)).coerceAtLeast(9f)
    }

    val fm = paint.fontMetrics
    val lineHeight = (fm.descent - fm.ascent) * 1.25f
    val verticalPad = (paint.textSize * 0.65f).coerceAtLeast(8f)
    val marginHeight = (verticalPad * 2f + lineHeight * lines.size).roundToInt().coerceAtLeast(40)

    val result = Bitmap.createBitmap(source.width, source.height + marginHeight, Bitmap.Config.ARGB_8888)
    result.eraseColor(Color.BLACK)
    val canvas = Canvas(result)
    canvas.drawColor(Color.BLACK)

    var baselineY = verticalPad - fm.ascent
    lines.forEach { line ->
      canvas.drawText(line, horizontalPad, baselineY, paint)
      baselineY += lineHeight
    }

    canvas.drawBitmap(source, 0f, marginHeight.toFloat(), null)
    return result
  }

  private fun buildSensorXmpPacket(
    captureTimeMs: Long,
    triggerEnglish: String,
    telemetry: SensorTelemetry,
  ): String {
    return buildString {
      append("<?xpacket begin=\"\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>")
      append("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">")
      append("<rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">")
      append("<rdf:Description rdf:about=\"\" xmlns:gs=\"http://geoshutter.example.com/ns/1.0/\">")
      append("<gs:Trigger>").append(triggerEnglish).append("</gs:Trigger>")
      append("<gs:TimestampMs>").append(captureTimeMs).append("</gs:TimestampMs>")
      append("<gs:PitchDeg>").append(String.format(Locale.US, "%.2f", telemetry.pitchDeg)).append("</gs:PitchDeg>")
      append("<gs:RollDeg>").append(String.format(Locale.US, "%.2f", telemetry.rollDeg)).append("</gs:RollDeg>")
      append("<gs:AzimuthDeg>").append(String.format(Locale.US, "%.2f", telemetry.effectiveCompassDeg)).append("</gs:AzimuthDeg>")
      append("<gs:EstimatedSpeedKmh>").append(String.format(Locale.US, "%.2f", telemetry.estimatedSpeedKmh)).append("</gs:EstimatedSpeedKmh>")
      append("<gs:AccelMagnitudeMs2>").append(String.format(Locale.US, "%.3f", telemetry.linearAccelMagnitude)).append("</gs:AccelMagnitudeMs2>")
      append("<gs:AccelX>").append(String.format(Locale.US, "%.3f", telemetry.accelX)).append("</gs:AccelX>")
      append("<gs:AccelY>").append(String.format(Locale.US, "%.3f", telemetry.accelY)).append("</gs:AccelY>")
      append("<gs:AccelZ>").append(String.format(Locale.US, "%.3f", telemetry.accelZ)).append("</gs:AccelZ>")
      telemetry.gyroX?.let { append("<gs:GyroX>").append(String.format(Locale.US, "%.4f", it)).append("</gs:GyroX>") }
      telemetry.gyroY?.let { append("<gs:GyroY>").append(String.format(Locale.US, "%.4f", it)).append("</gs:GyroY>") }
      telemetry.gyroZ?.let { append("<gs:GyroZ>").append(String.format(Locale.US, "%.4f", it)).append("</gs:GyroZ>") }
      telemetry.pressureHpa?.let { append("<gs:PressureHpa>").append(String.format(Locale.US, "%.2f", it)).append("</gs:PressureHpa>") }
      telemetry.lightLux?.let { append("<gs:LightLux>").append(String.format(Locale.US, "%.1f", it)).append("</gs:LightLux>") }
      append("</rdf:Description></rdf:RDF></x:xmpmeta><?xpacket end=\"w\"?>")
    }
  }

  private fun buildSummary(
    exif: ExifInterface,
    displayTime: String,
    telemetry: SensorTelemetry,
    effectiveExposureNs: Long?,
    effectiveIso: Int?,
    aperture: Float,
    focalLen: Float,
    evValue: Double,
    triggerReason: String,
  ): ExifSummary {
    val latLon = exif.latLong
    val coordsText =
      if (latLon != null) {
        String.format(Locale.US, "%.6f, %.6f", latLon[0], latLon[1])
      } else {
        "未取得 (GPS待機中)"
      }

    val accuracyText =
      telemetry.horizontalAccuracyMeters?.let { String.format(Locale.US, "±%.1f m", it) } ?: "—"

    val dirRef = if (telemetry.isTrueNorth) "真北" else "磁北"
    val compass = telemetry.effectiveCompassDeg
    val cardinal = SensorTelemetryManager.formatCardinalDirection(compass)
    val dirText = String.format(Locale.US, "%.0f° %s (%s)", compass, cardinal, dirRef)

    val ssText = formatShutterSpeed(effectiveExposureNs)
    val isoText = effectiveIso?.let { "ISO $it" } ?: "ISO Auto"
    val evText = String.format(Locale.US, "%+.1f EV", evValue)
    val exposureText = "$ssText · $isoText · F$aperture · $evText"

    val speedText =
      String.format(
        Locale.US,
        "加速度 %.1f km/h (|a|=%.2f m/s²)",
        telemetry.estimatedSpeedKmh,
        telemetry.linearAccelMagnitude,
      )

    val fields = buildList {
      add(ExifField("撮影時刻 (SubSec)", displayTime))
      add(ExifField("トリガー", triggerReason))
      add(ExifField("緯度 / 経度", coordsText))
      add(
        ExifField(
          "標高",
          telemetry.altitudeMeters?.let { String.format(Locale.US, "%.1f m", it) } ?: "—",
        )
      )
      add(ExifField("GPS水平精度", accuracyText))
      add(ExifField("方角 (Azimuth)", dirText))
      add(
        ExifField(
          "傾き (Pitch / Roll)",
          String.format(Locale.US, "%+.1f° / %+.1f°", telemetry.pitchDeg, telemetry.rollDeg),
        )
      )
      add(ExifField("加速度推定速度", String.format(Locale.US, "%.2f km/h", telemetry.estimatedSpeedKmh)))
      add(
        ExifField(
          "加速度ベクトル",
          String.format(
            Locale.US,
            "X:%+.2f Y:%+.2f Z:%+.2f m/s²",
            telemetry.accelX,
            telemetry.accelY,
            telemetry.accelZ,
          ),
        )
      )
      if (telemetry.gyroX != null && telemetry.gyroY != null && telemetry.gyroZ != null) {
        add(
          ExifField(
            "角速度 (Gyro)",
            String.format(
              Locale.US,
              "X:%+.2f Y:%+.2f Z:%+.2f rad/s",
              telemetry.gyroX,
              telemetry.gyroY,
              telemetry.gyroZ,
            ),
          )
        )
      }
      telemetry.pressureHpa?.let {
        add(ExifField("気圧 (Barometer)", String.format(Locale.US, "%.1f hPa", it)))
      }
      telemetry.lightLux?.let {
        add(ExifField("照度 (Light)", String.format(Locale.US, "%.0f lx", it)))
      }
      telemetry.gpsSpeedKmh?.let {
        add(ExifField("GPS速度", String.format(Locale.US, "%.2f km/h", it)))
      }
      add(ExifField("シャッター / ISO", "$ssText · $isoText"))
      add(ExifField("絞り / 焦点距離", String.format(Locale.US, "f/%.1f · %.1f mm", aperture, focalLen)))
      add(ExifField("露出補正", evText))
      add(ExifField("端末モデル", "${Build.MANUFACTURER} ${Build.MODEL}"))
      exif.getAttribute(ExifInterface.TAG_USER_COMMENT)?.let {
        add(ExifField("UserComment", it))
      }
    }

    return ExifSummary(
      capturedAtFormatted = displayTime,
      coordinatesFormatted = coordsText,
      gpsAccuracyFormatted = accuracyText,
      directionFormatted = dirText,
      exposureFormatted = exposureText,
      speedSensorFormatted = speedText,
      allFields = fields,
    )
  }

  fun formatShutterSpeed(exposureNs: Long?): String {
    if (exposureNs == null || exposureNs <= 0L) return "SS Auto"
    val sec = exposureNs / 1_000_000_000.0
    return if (sec >= 0.5) {
      String.format(Locale.US, "%.1fs", sec)
    } else {
      val denom = (1.0 / sec).roundToInt().coerceAtLeast(1)
      "1/${denom}s"
    }
  }

  private fun toPositiveRational(value: Double, scale: Int): String {
    val num = (value.coerceAtLeast(0.0) * scale).roundToInt()
    return "$num/$scale"
  }

  private fun toSignedRational(value: Double, scale: Int): String {
    val num = (value * scale).roundToInt()
    return "$num/$scale"
  }
}
