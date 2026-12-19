package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.Surface
import androidx.test.core.app.ApplicationProvider
import com.example.exif.ExifMetadataWriter
import com.example.sensor.SensorTelemetryManager
import com.example.ui.CameraViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `sensor telemetry manager works safely with application context`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val manager = SensorTelemetryManager(app)
    manager.setDisplayRotation(Surface.ROTATION_90)
    manager.startSensors()
    val vm = CameraViewModel(app)
    vm.startSensors()
    vm.updateTargetRotation(Surface.ROTATION_0)
    assertNotNull(vm.uiState.value.telemetry)
    vm.stopSensors()
    manager.stopSensors()
  }

  @Test
  fun `prependBlackTelemetryMargin adds black top header above photo`() {
    val src = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
    src.eraseColor(Color.BLUE)
    val stamped =
      ExifMetadataWriter.prependBlackTelemetryMargin(
        source = src,
        lines =
          listOf(
            "TIME: 2026-12-17 08:10:15.123 +09:00 | MODE: INTERVAL (60fps)",
            "TILT Pitch:+12.3deg Roll:-1.5deg | SPD:4.5 km/h",
          ),
      )
    assertEquals(640, stamped.width)
    assertTrue("Expected top margin added above 480px photo", stamped.height > 480)
    // Corner pixel inside top margin should be black
    assertEquals(Color.BLACK, stamped.getPixel(0, 0))
  }
}
