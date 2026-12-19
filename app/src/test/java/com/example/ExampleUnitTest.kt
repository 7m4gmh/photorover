package com.example

import com.example.exif.ExifMetadataWriter
import com.example.model.IntervalBounds
import com.example.model.SensorTelemetry
import com.example.model.defaultSpeedRules
import com.example.sensor.SensorTelemetryManager
import com.example.ui.CameraViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun defaultSpeedRules_matchExpectedZones() {
    val rules = defaultSpeedRules()

    val zeroRule = rules.first { it.matches(0.0f) }
    assertTrue(zeroRule.isStandby)
    assertEquals(null, zeroRule.intervalUs)

    val creepingRule = rules.first { it.matches(0.4f) }
    assertTrue(creepingRule.isStandby)
    assertEquals(null, creepingRule.intervalUs)

    val walkRule = rules.first { it.matches(0.5f) }
    assertFalse(walkRule.isStandby)
    assertEquals(1_000_000L, walkRule.intervalUs)

    val slowWalkRule = rules.first { it.matches(3.2f) }
    assertFalse(slowWalkRule.isStandby)
    assertEquals(1_000_000L, slowWalkRule.intervalUs)

    val jogRule = rules.first { it.matches(4.0f) }
    assertFalse(jogRule.isStandby)
    assertEquals(500_000L, jogRule.intervalUs)

    val runRule = rules.first { it.matches(7.5f) }
    assertFalse(runRule.isStandby)
    assertEquals(500_000L, runRule.intervalUs)

    val fastRule = rules.first { it.matches(10.0f) }
    assertFalse(fastRule.isStandby)
    assertEquals(100_000L, fastRule.intervalUs)
  }

  @Test
  fun defaultCameraSettings_matchExpectedDefaults() {
    val defaults = com.example.model.CameraSettingsState()
    assertTrue(defaults.isShutterManual)
    assertEquals(2_000_000L, defaults.shutterSpeedNs)
    assertEquals("1/500s", ExifMetadataWriter.formatShutterSpeed(defaults.shutterSpeedNs))
    assertEquals(com.example.model.FocusMode.FIXED, defaults.focusMode)
    assertEquals(0f, defaults.manualFocusNormalized, 0.0001f)
  }

  @Test
  fun formattingHelpers_produceExpectedStrings() {
    assertEquals("1/125s", ExifMetadataWriter.formatShutterSpeed(8_000_000L))
    assertEquals("0.5s", ExifMetadataWriter.formatShutterSpeed(500_000_000L))
    assertEquals("01:02:03", CameraViewModel.formatDurationHms(3723L))
    assertEquals("60fps", IntervalBounds.formatIntervalCompact(16_667L))
    assertEquals("2fps", IntervalBounds.formatIntervalCompact(500_000L))
    assertEquals("10秒", IntervalBounds.formatIntervalCompact(10_000_000L))
    assertEquals("N", SensorTelemetryManager.formatCardinalDirection(358f))
    assertEquals("SE", SensorTelemetryManager.formatCardinalDirection(135f))
  }

  @Test
  fun topMarginBannerLines_useOnlyRomanAsciiCharacters() {
    val telemetry =
      SensorTelemetry(
        accelX = 0.12f,
        accelY = 0.34f,
        accelZ = -0.21f,
        linearAccelMagnitude = 0.42f,
        estimatedSpeedKmh = 4.5f,
        azimuthDeg = 142f,
        pitchDeg = 12.3f,
        rollDeg = -1.5f,
        gyroX = 0.01f,
        gyroY = -0.02f,
        gyroZ = 0.0f,
        pressureHpa = 1013.2f,
        lightLux = 420f,
        latitude = 35.681236,
        longitude = 139.767125,
        horizontalAccuracyMeters = 3.2f,
        altitudeMeters = 41.0,
      )
    val lines =
      ExifMetadataWriter.buildTopMarginLines(
        bannerDateStr = "2026-12-17 08:10:15",
        subSecStr = "123",
        offsetStr = "+09:00",
        triggerReasonEnglish = "INTERVAL (60fps)",
        telemetry = telemetry,
        effectiveExposureNs = 4_000_000L,
        effectiveIso = 200,
        evValue = 0.0,
      )
    assertTrue(lines.size == 4)
    lines.forEach { line ->
      assertTrue("Expected ASCII-only banner line: $line", line.all { it.code in 32..126 })
    }
  }
}
