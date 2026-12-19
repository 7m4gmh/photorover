package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ScreenLockLandscape
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.exif.ExifMetadataWriter
import com.example.model.CameraHardwareCapabilities
import com.example.model.CameraSettingsState
import com.example.model.ControlTab
import com.example.model.FocusMode
import com.example.model.IntervalBounds
import com.example.model.LiveCaptureMetrics
import com.example.model.OrientationLock
import com.example.model.SensorTelemetry
import com.example.model.SpeedRule
import com.example.model.WhiteBalanceMode
import com.example.ui.CameraViewModel
import com.example.ui.theme.CineAmber
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.SignalEmerald
import java.util.Locale
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun ProControlRack(
  selectedTab: ControlTab,
  settings: CameraSettingsState,
  capabilities: CameraHardwareCapabilities,
  liveMetrics: LiveCaptureMetrics,
  telemetry: SensorTelemetry,
  activeSpeedRule: SpeedRule?,
  onSetEv: (Int) -> Unit,
  onSetShutterManual: (Boolean) -> Unit,
  onSetShutterNs: (Long) -> Unit,
  onSetIsoManual: (Boolean) -> Unit,
  onSetIsoValue: (Int) -> Unit,
  onSetFocusMode: (FocusMode) -> Unit,
  onSetManualFocus: (Float) -> Unit,
  onSetWbMode: (WhiteBalanceMode) -> Unit,
  onSetIntervalUs: (Long) -> Unit,
  onSetMaxDurationSec: (Long) -> Unit,
  onSetOrientationLock: (OrientationLock) -> Unit,
  onSetSpeedSensitivity: (Float) -> Unit,
  onResetSpeedEstimate: () -> Unit,
  onUpdateSpeedRule: (SpeedRule) -> Unit,
  onAdjustSpeedBoundary: (Int, Float) -> Unit,
  onResetSpeedRules: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
    tonalElevation = 6.dp,
  ) {
    Column(
      modifier = Modifier.padding(14.dp).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      when (selectedTab) {
        ControlTab.EXPOSURE ->
          ExposureControlSection(
            settings = settings,
            capabilities = capabilities,
            liveMetrics = liveMetrics,
            onSetEv = onSetEv,
            onSetShutterManual = onSetShutterManual,
            onSetShutterNs = onSetShutterNs,
            onSetIsoManual = onSetIsoManual,
            onSetIsoValue = onSetIsoValue,
          )
        ControlTab.FOCUS_WB ->
          FocusAndWbSection(
            settings = settings,
            capabilities = capabilities,
            onSetFocusMode = onSetFocusMode,
            onSetManualFocus = onSetManualFocus,
            onSetWbMode = onSetWbMode,
          )
        ControlTab.CONTINUOUS_TIMER ->
          ContinuousAndTimerSection(
            settings = settings,
            capabilities = capabilities,
            onSetIntervalUs = onSetIntervalUs,
            onSetMaxDurationSec = onSetMaxDurationSec,
            onSetOrientationLock = onSetOrientationLock,
          )
        ControlTab.SPEED_TRIGGER ->
          SpeedTriggerSection(
            settings = settings,
            telemetry = telemetry,
            activeRule = activeSpeedRule,
            onSetSpeedSensitivity = onSetSpeedSensitivity,
            onResetSpeedEstimate = onResetSpeedEstimate,
            onUpdateSpeedRule = onUpdateSpeedRule,
            onAdjustSpeedBoundary = onAdjustSpeedBoundary,
            onResetSpeedRules = onResetSpeedRules,
          )
      }
    }
  }
}

@Composable
private fun ExposureControlSection(
  settings: CameraSettingsState,
  capabilities: CameraHardwareCapabilities,
  liveMetrics: LiveCaptureMetrics,
  onSetEv: (Int) -> Unit,
  onSetShutterManual: (Boolean) -> Unit,
  onSetShutterNs: (Long) -> Unit,
  onSetIsoManual: (Boolean) -> Unit,
  onSetIsoValue: (Int) -> Unit,
) {
  val evValue = settings.exposureCompensationIndex * capabilities.evStep.toFloat()
  val isManualAe = settings.isShutterManual || settings.isIsoManual

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Icon(Icons.Default.Exposure, contentDescription = null, tint = CineAmber, modifier = Modifier.size(18.dp))
      Text("露出補正 (EV)", style = MaterialTheme.typography.titleSmall)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = if (isManualAe) "マニュアルAE中" else String.format(Locale.US, "%+.1f EV", evValue),
        style = MaterialTheme.typography.labelMedium,
        color = if (isManualAe) MaterialTheme.colorScheme.onSurfaceVariant else CineAmber,
      )
      if (settings.exposureCompensationIndex != 0 && !isManualAe) {
        TextButton(onClick = { onSetEv(0) }, modifier = Modifier.testTag("ev_reset_button")) {
          Text("0に戻す")
        }
      }
    }
  }

  val evLower = capabilities.evRange.lower
  val evUpper = capabilities.evRange.upper
  if (evUpper > evLower) {
    Slider(
      value = settings.exposureCompensationIndex.toFloat(),
      onValueChange = { onSetEv(it.roundToInt()) },
      valueRange = evLower.toFloat()..evUpper.toFloat(),
      steps = (evUpper - evLower - 1).coerceAtLeast(0),
      enabled = !isManualAe,
      colors = SliderDefaults.colors(thumbColor = CineAmber, activeTrackColor = CineAmber),
      modifier = Modifier.testTag("ev_slider"),
    )
  }

  HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

  val liveSs = ExifMetadataWriter.formatShutterSpeed(liveMetrics.exposureTimeNs)
  val targetSs = ExifMetadataWriter.formatShutterSpeed(settings.shutterSpeedNs)
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column {
      Text("シャッター速度", style = MaterialTheme.typography.titleSmall)
      Text(
        text = if (settings.isShutterManual) "固定: $targetSs" else "自動 (現在 $liveSs)",
        style = MaterialTheme.typography.labelMedium,
        color = if (settings.isShutterManual) CineAmber else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(if (settings.isShutterManual) "固定" else "自動", style = MaterialTheme.typography.bodySmall)
      Switch(
        checked = settings.isShutterManual,
        onCheckedChange = onSetShutterManual,
        enabled = capabilities.hasManualSensorControl,
        modifier = Modifier.testTag("shutter_manual_switch"),
      )
    }
  }

  val shutterPresets =
    listOf(
      "1/4000" to 250_000L,
      "1/1000" to 1_000_000L,
      "1/500" to 2_000_000L,
      "1/250" to 4_000_000L,
      "1/125" to 8_000_000L,
      "1/60" to 16_666_666L,
      "1/30" to 33_333_333L,
      "1/15" to 66_666_666L,
      "1/4" to 250_000_000L,
      "1/2s" to 500_000_000L,
    ).filter {
      it.second in capabilities.exposureTimeRangeNs.lower..capabilities.exposureTimeRangeNs.upper
    }

  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    shutterPresets.forEach { (label, ns) ->
      val selected = settings.isShutterManual && kotlin.math.abs(settings.shutterSpeedNs - ns) < ns / 5
      FilterChip(
        selected = selected,
        onClick = { onSetShutterNs(ns) },
        enabled = capabilities.hasManualSensorControl,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
      )
    }
  }

  HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

  val liveIsoText = liveMetrics.iso?.let { "ISO $it" } ?: "Auto"
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column {
      Text("ISO感度", style = MaterialTheme.typography.titleSmall)
      Text(
        text = if (settings.isIsoManual) "固定: ISO ${settings.isoValue}" else "自動 (現在 $liveIsoText)",
        style = MaterialTheme.typography.labelMedium,
        color = if (settings.isIsoManual) CineAmber else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(if (settings.isIsoManual) "固定" else "自動", style = MaterialTheme.typography.bodySmall)
      Switch(
        checked = settings.isIsoManual,
        onCheckedChange = onSetIsoManual,
        enabled = capabilities.hasManualSensorControl,
        modifier = Modifier.testTag("iso_manual_switch"),
      )
    }
  }

  val isoPresets =
    listOf(50, 100, 200, 400, 800, 1600, 3200, 6400).filter {
      it in capabilities.isoRange.lower..capabilities.isoRange.upper
    }
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    isoPresets.forEach { iso ->
      val selected = settings.isIsoManual && settings.isoValue == iso
      FilterChip(
        selected = selected,
        onClick = { onSetIsoValue(iso) },
        enabled = capabilities.hasManualSensorControl,
        label = { Text("$iso", style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
      )
    }
  }

  if (capabilities.isoRange.upper > capabilities.isoRange.lower && settings.isIsoManual) {
    Slider(
      value = settings.isoValue.toFloat(),
      onValueChange = { onSetIsoValue((it / 25f).roundToInt() * 25) },
      valueRange = capabilities.isoRange.lower.toFloat()..capabilities.isoRange.upper.toFloat(),
      colors = SliderDefaults.colors(thumbColor = CineAmber, activeTrackColor = CineAmber),
    )
  }

  if (!capabilities.hasManualSensorControl) {
    Text(
      text = "※ この端末のカメラは手動シャッター/ISO非対応のため自動露出で動作します",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusAndWbSection(
  settings: CameraSettingsState,
  capabilities: CameraHardwareCapabilities,
  onSetFocusMode: (FocusMode) -> Unit,
  onSetManualFocus: (Float) -> Unit,
  onSetWbMode: (WhiteBalanceMode) -> Unit,
) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Icon(Icons.Default.CenterFocusStrong, contentDescription = null, tint = CineAmber, modifier = Modifier.size(18.dp))
    Text("フォーカス (AF / 固定)", style = MaterialTheme.typography.titleSmall)
  }

  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    FilterChip(
      selected = settings.focusMode == FocusMode.AUTO,
      onClick = { onSetFocusMode(FocusMode.AUTO) },
      label = { Text("自動フォーカス (AF)") },
      modifier = Modifier.testTag("focus_auto_chip"),
    )
    FilterChip(
      selected = settings.focusMode == FocusMode.FIXED,
      onClick = { onSetFocusMode(FocusMode.FIXED) },
      label = { Text("フォーカス固定 (MF)") },
      modifier = Modifier.testTag("focus_fixed_chip"),
    )
  }

  if (settings.focusMode == FocusMode.FIXED && capabilities.hasManualFocus) {
    val diopter = settings.manualFocusNormalized * capabilities.minimumFocusDistance
    val distText =
      if (diopter < 0.05f) "∞ 無限遠"
      else String.format(Locale.US, "%.2f m", 1.0f / diopter)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text("ピント距離", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(distText, style = MaterialTheme.typography.labelMedium, color = CineAmber)
    }
    Slider(
      value = settings.manualFocusNormalized,
      onValueChange = onSetManualFocus,
      valueRange = 0f..1f,
      colors = SliderDefaults.colors(thumbColor = CineAmber, activeTrackColor = CineAmber),
      modifier = Modifier.testTag("manual_focus_slider"),
    )
  } else if (settings.focusMode == FocusMode.AUTO) {
    Text(
      text = "プレビュー画面をタップするとその位置にピントを合わせます",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }

  HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Icon(Icons.Default.WbSunny, contentDescription = null, tint = CineAmber, modifier = Modifier.size(18.dp))
    Text("ホワイトバランス (自動 / 固定)", style = MaterialTheme.typography.titleSmall)
  }

  val wbOptions =
    listOf(
      WhiteBalanceMode.AUTO to "自動 (AWB)",
      WhiteBalanceMode.LOCK_CURRENT to "現在値で固定",
      WhiteBalanceMode.DAYLIGHT to "固定: 太陽光",
      WhiteBalanceMode.CLOUDY to "固定: 曇天",
      WhiteBalanceMode.TUNGSTEN to "固定: 電球",
      WhiteBalanceMode.FLUORESCENT to "固定: 蛍光灯",
    )

  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    wbOptions.forEach { (mode, label) ->
      FilterChip(
        selected = settings.whiteBalanceMode == mode,
        onClick = { onSetWbMode(mode) },
        leadingIcon =
          if (mode == WhiteBalanceMode.LOCK_CURRENT) {
            { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp)) }
          } else null,
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContinuousAndTimerSection(
  settings: CameraSettingsState,
  capabilities: CameraHardwareCapabilities,
  onSetIntervalUs: (Long) -> Unit,
  onSetMaxDurationSec: (Long) -> Unit,
  onSetOrientationLock: (OrientationLock) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Icon(Icons.Default.Timer, contentDescription = null, tint = CineAmber, modifier = Modifier.size(18.dp))
      Text("連続撮影間隔 (60fps〜10秒)", style = MaterialTheme.typography.titleSmall)
    }
    Text(
      text = IntervalBounds.formatIntervalJa(settings.intervalUs),
      style = MaterialTheme.typography.labelMedium,
      color = CineAmber,
    )
  }

  val intervalPresets =
    listOf(
      "60fps" to 16_667L,
      "30fps" to 33_333L,
      "15fps" to 66_667L,
      "10fps" to 100_000L,
      "5fps" to 200_000L,
      "2fps" to 500_000L,
      "1秒" to 1_000_000L,
      "2秒" to 2_000_000L,
      "5秒" to 5_000_000L,
      "10秒" to 10_000_000L,
    )

  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    intervalPresets.forEach { (label, us) ->
      val isSelected = kotlin.math.abs(settings.intervalUs - us) <= (us / 20L).coerceAtLeast(500L)
      FilterChip(
        selected = isSelected,
        onClick = { onSetIntervalUs(us) },
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
      )
    }
  }

  // Logarithmic slider from 60fps (16_667us) to 10s (10_000_000us)
  val minLog = ln(IntervalBounds.MIN_INTERVAL_US.toDouble())
  val maxLog = ln(IntervalBounds.MAX_INTERVAL_US.toDouble())
  val sliderPos =
    ((ln(settings.intervalUs.toDouble()) - minLog) / (maxLog - minLog)).toFloat().coerceIn(0f, 1f)

  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Slider(
      value = sliderPos,
      onValueChange = { pos ->
        val rawUs = exp(minLog + pos * (maxLog - minLog)).roundToLong()
        onSetIntervalUs(rawUs)
      },
      valueRange = 0f..1f,
      colors = SliderDefaults.colors(thumbColor = CineAmber, activeTrackColor = CineAmber),
      modifier = Modifier.testTag("interval_log_slider"),
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text("60 fps (高速)", style = MaterialTheme.typography.labelSmall, color = MutedSlate)
      Text(
        "端末最大 ${capabilities.maxSupportedFps}fps 対応",
        style = MaterialTheme.typography.labelSmall,
        color = CyanTelemetry,
      )
      Text("10.0秒 (低速)", style = MaterialTheme.typography.labelSmall, color = MutedSlate)
    }
  }

  HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

  val totalSec = settings.maxDurationSeconds
  val hours = (totalSec / 3600L).toInt()
  val minutes = ((totalSec % 3600L) / 60L).toInt()
  val seconds = (totalSec % 60L).toInt()

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text("最大動作時間 (時・分・秒)", style = MaterialTheme.typography.titleSmall)
    Text(
      text = if (totalSec == 0L) "無制限" else CameraViewModel.formatDurationHms(totalSec),
      style = MaterialTheme.typography.labelMedium,
      color = if (totalSec == 0L) MaterialTheme.colorScheme.onSurfaceVariant else CineAmber,
    )
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    DurationUnitStepper(
      label = "時間",
      value = hours,
      onDecrement = {
        val nh = (hours - 1).coerceAtLeast(0)
        onSetMaxDurationSec(nh * 3600L + minutes * 60L + seconds)
      },
      onIncrement = {
        val nh = (hours + 1).coerceAtMost(23)
        onSetMaxDurationSec(nh * 3600L + minutes * 60L + seconds)
      },
      modifier = Modifier.weight(1f),
    )
    DurationUnitStepper(
      label = "分",
      value = minutes,
      onDecrement = {
        val nm = if (minutes == 0) 59 else minutes - 1
        onSetMaxDurationSec(hours * 3600L + nm * 60L + seconds)
      },
      onIncrement = {
        val nm = (minutes + 1) % 60
        onSetMaxDurationSec(hours * 3600L + nm * 60L + seconds)
      },
      modifier = Modifier.weight(1f),
    )
    DurationUnitStepper(
      label = "秒",
      value = seconds,
      onDecrement = {
        val ns = if (seconds == 0) 55 else ((seconds - 5).coerceAtLeast(0))
        onSetMaxDurationSec(hours * 3600L + minutes * 60L + ns)
      },
      onIncrement = {
        val ns = (seconds + 5) % 60
        onSetMaxDurationSec(hours * 3600L + minutes * 60L + ns)
      },
      modifier = Modifier.weight(1f),
    )
  }

  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    listOf(
      "無制限" to 0L,
      "30秒" to 30L,
      "1分" to 60L,
      "5分" to 300L,
      "30分" to 1800L,
      "1時間" to 3600L,
    ).forEach { (label, sec) ->
      FilterChip(
        selected = settings.maxDurationSeconds == sec,
        onClick = { onSetMaxDurationSec(sec) },
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
      )
    }
  }

  HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

  Text("画面の縦横指定（どちらか一方に固定）", style = MaterialTheme.typography.titleSmall)
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    FilterChip(
      selected = settings.orientationLock == OrientationLock.PORTRAIT,
      onClick = { onSetOrientationLock(OrientationLock.PORTRAIT) },
      leadingIcon = { Icon(Icons.Default.ScreenLockPortrait, contentDescription = null, modifier = Modifier.size(16.dp)) },
      label = { Text("縦向き固定") },
      modifier = Modifier.testTag("lock_portrait_chip"),
    )
    FilterChip(
      selected = settings.orientationLock == OrientationLock.LANDSCAPE,
      onClick = { onSetOrientationLock(OrientationLock.LANDSCAPE) },
      leadingIcon = { Icon(Icons.Default.ScreenLockLandscape, contentDescription = null, modifier = Modifier.size(16.dp)) },
      label = { Text("横向き固定") },
      modifier = Modifier.testTag("lock_landscape_chip"),
    )
  }
}

@Composable
private fun DurationUnitStepper(
  label: String,
  value: Int,
  onDecrement: () -> Unit,
  onIncrement: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = ObsidianSurfaceElevated,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        IconButton(onClick = onDecrement) {
          Icon(Icons.Default.Remove, contentDescription = "${label}を減らす", modifier = Modifier.size(18.dp))
        }
        Text(
          text = String.format("%02d", value),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        IconButton(onClick = onIncrement) {
          Icon(Icons.Default.Add, contentDescription = "${label}を増やす", modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedTriggerSection(
  settings: CameraSettingsState,
  telemetry: SensorTelemetry,
  activeRule: SpeedRule?,
  onSetSpeedSensitivity: (Float) -> Unit,
  onResetSpeedEstimate: () -> Unit,
  onUpdateSpeedRule: (SpeedRule) -> Unit,
  onAdjustSpeedBoundary: (Int, Float) -> Unit,
  onResetSpeedRules: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Icon(Icons.Default.Speed, contentDescription = null, tint = SignalEmerald, modifier = Modifier.size(18.dp))
      Text("速度連動シャッター設定", style = MaterialTheme.typography.titleSmall)
    }
    OutlinedButton(onClick = onResetSpeedEstimate, modifier = Modifier.testTag("reset_speed_button")) {
      Text("0 km/h較正", style = MaterialTheme.typography.bodySmall)
    }
  }

  // Clear Visual Speedometer + Active Zone Spectrum Bar
  val speed = telemetry.estimatedSpeedKmh
  val isStandby = activeRule == null || activeRule.isStandby
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = ObsidianSurfaceElevated,
    border =
      BorderStroke(
        1.dp,
        if (isStandby) MaterialTheme.colorScheme.outline else SignalEmerald.copy(alpha = 0.8f),
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text("加速度センサー推定速度", style = MaterialTheme.typography.labelSmall, color = MutedSlate)
          Text(
            text = String.format(Locale.US, "%.1f km/h", speed),
            style = MaterialTheme.typography.headlineSmall,
            color = if (isStandby) MutedSlate else SignalEmerald,
          )
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (isStandby) ObsidianSurfaceHigh else MaterialTheme.colorScheme.tertiaryContainer,
          border = BorderStroke(1.dp, if (isStandby) MutedSlate.copy(alpha = 0.5f) else SignalEmerald),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            if (isStandby) {
              Icon(Icons.Default.PauseCircleOutline, contentDescription = null, tint = MutedSlate, modifier = Modifier.size(16.dp))
            }
            Text(
              text = activeRule?.rateLabel() ?: "待機（撮影停止）",
              style = MaterialTheme.typography.titleSmall,
              color = if (isStandby) MutedSlate else SignalEmerald,
            )
          }
        }
      }

      // Visual Multi-Zone Spectrum Bar (0 .. 15+ km/h)
      val maxScale = 15f
      val zoneColors = listOf(MutedSlate.copy(alpha = 0.45f), SignalEmerald, CineAmber, CyanTelemetry)
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.fillMaxWidth().height(16.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth().height(10.dp).align(Alignment.Center).clip(RoundedCornerShape(5.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            settings.speedRules.forEachIndexed { idx, rule ->
              val end = (rule.maxSpeedKmh ?: maxScale).coerceAtMost(maxScale)
              val start = rule.minSpeedKmh.coerceAtMost(maxScale)
              val weight = (end - start).coerceAtLeast(1.2f)
              val color = zoneColors.getOrElse(idx) { CineAmber }
              val isActive = activeRule?.id == rule.id
              Box(
                modifier =
                  Modifier.weight(weight)
                    .fillMaxHeight()
                    .background(if (isActive) color else color.copy(alpha = 0.35f)),
              )
            }
          }

          // Current speed indicator needle
          val needleFraction = (speed / maxScale).coerceIn(0f, 0.98f)
          Row(modifier = Modifier.fillMaxWidth()) {
            if (needleFraction > 0.01f) {
              Spacer(Modifier.weight(needleFraction))
            }
            Box(
              modifier =
                Modifier.width(4.dp)
                  .height(16.dp)
                  .background(Color.White, RoundedCornerShape(2.dp)),
            )
            if (1f - needleFraction > 0.01f) {
              Spacer(Modifier.weight((1f - needleFraction).coerceAtLeast(0.01f)))
            }
          }
        }

        // Compact zone summary legend right below bar
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          settings.speedRules.forEachIndexed { idx, rule ->
            val minTxt = formatSpeedEdge(rule.minSpeedKmh)
            val rangeTxt =
              if (rule.maxSpeedKmh != null) "$minTxt-${formatSpeedEdge(rule.maxSpeedKmh)}"
              else "${minTxt}+"
            val color = zoneColors.getOrElse(idx) { CineAmber }
            Text(
              text = "${rangeTxt}km:${rule.compactRateLabel()}",
              style = MaterialTheme.typography.labelSmall,
              color = if (activeRule?.id == rule.id) color else MutedSlate,
            )
          }
        }
      }
    }
  }

  // Sensitivity calibration
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text("加速度感度ゲイン", style = MaterialTheme.typography.bodySmall, color = MutedSlate)
    Text(
      String.format(Locale.US, "%.2fx (|a|=%.2f m/s²)", settings.speedSensitivityMultiplier, telemetry.linearAccelMagnitude),
      style = MaterialTheme.typography.labelSmall,
    )
  }
  Slider(
    value = settings.speedSensitivityMultiplier,
    onValueChange = onSetSpeedSensitivity,
    valueRange = 0.5f..2.0f,
    colors = SliderDefaults.colors(thumbColor = SignalEmerald, activeTrackColor = SignalEmerald),
  )

  HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text("速度帯ごとのシャッター間隔", style = MaterialTheme.typography.titleSmall)
    TextButton(onClick = onResetSpeedRules) {
      Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(4.dp))
      Text("初期値に戻す")
    }
  }

  val rateChoices: List<Pair<String, Long?>> =
    listOf(
      "待機" to null,
      "10秒" to 10_000_000L,
      "5秒" to 5_000_000L,
      "2秒" to 2_000_000L,
      "1秒" to 1_000_000L,
      "2fps" to 500_000L,
      "5fps" to 200_000L,
      "10fps" to 100_000L,
      "30fps" to 33_333L,
      "60fps" to 16_667L,
    )

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    settings.speedRules.forEachIndexed { idx, rule ->
      val isCurrent = activeRule?.id == rule.id
      val rangeLabel =
        if (rule.maxSpeedKmh != null) {
          String.format(Locale.US, "%.1f 〜 %.1f km/h", rule.minSpeedKmh, rule.maxSpeedKmh)
        } else {
          String.format(Locale.US, "%.1f km/h 以上", rule.minSpeedKmh)
        }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isCurrent) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f) else ObsidianSurfaceElevated,
        border =
          if (isCurrent) BorderStroke(1.5.dp, SignalEmerald)
          else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
      ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          // Clear "If Speed Range -> Shooting Interval" row
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${rule.label}（$rangeLabel）",
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) SignalEmerald else MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "撮影頻度: ${rule.rateLabel()}",
                style = MaterialTheme.typography.labelMedium,
                color = if (rule.isStandby) MutedSlate else CineAmber,
              )
            }

            // Upper speed threshold +/- stepper (for rules 0..2)
            if (idx < settings.speedRules.size - 1) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onAdjustSpeedBoundary(idx, -0.5f) }) {
                  Icon(Icons.Default.Remove, contentDescription = "上限速度を下げる", modifier = Modifier.size(16.dp))
                }
                Text(
                  text = String.format(Locale.US, "〜%.1f", rule.maxSpeedKmh ?: 0f),
                  style = MaterialTheme.typography.labelSmall,
                  color = CyanTelemetry,
                )
                IconButton(onClick = { onAdjustSpeedBoundary(idx, +0.5f) }) {
                  Icon(Icons.Default.Add, contentDescription = "上限速度を上げる", modifier = Modifier.size(16.dp))
                }
              }
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            rateChoices.forEach { (choiceLabel, us) ->
              val selected =
                if (us == null) rule.isStandby
                else !rule.isStandby && rule.intervalUs != null && kotlin.math.abs(rule.intervalUs - us) <= (us / 20L).coerceAtLeast(500L)
              FilterChip(
                selected = selected,
                onClick = {
                  onUpdateSpeedRule(
                    rule.copy(
                      isStandby = us == null,
                      intervalUs = us,
                    )
                  )
                },
                label = { Text(choiceLabel, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
              )
            }
          }
        }
      }
    }
  }
}

private fun formatSpeedEdge(value: Float): String {
  return if (value % 1f == 0f) value.toInt().toString()
  else String.format(Locale.US, "%.1f", value)
}

