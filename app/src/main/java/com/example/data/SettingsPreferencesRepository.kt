package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CameraSettingsState
import com.example.model.FocusMode
import com.example.model.IntervalBounds
import com.example.model.OrientationLock
import com.example.model.ShootingMode
import com.example.model.SpeedRule
import com.example.model.WhiteBalanceMode
import com.example.model.defaultSpeedRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "photorover_settings")

class SettingsPreferencesRepository(private val context: Context) {

  private object Keys {
    val SHOOTING_MODE = stringPreferencesKey("shooting_mode")
    val INTERVAL_US = longPreferencesKey("interval_us")
    val MAX_DURATION_SEC = longPreferencesKey("max_duration_sec")
    val ORIENTATION_LOCK = stringPreferencesKey("orientation_lock")
    val EXPOSURE_COMP = intPreferencesKey("exposure_comp")
    val SHUTTER_MANUAL = booleanPreferencesKey("shutter_manual")
    val SHUTTER_NS = longPreferencesKey("shutter_ns")
    val ISO_MANUAL = booleanPreferencesKey("iso_manual")
    val ISO_VALUE = intPreferencesKey("iso_value")
    val FOCUS_MODE = stringPreferencesKey("focus_mode")
    val FOCUS_MANUAL_NORM = floatPreferencesKey("focus_manual_norm")
    val WB_MODE = stringPreferencesKey("wb_mode")
    val USE_BACK_CAMERA = booleanPreferencesKey("use_back_camera")
    val SHOW_GRID = booleanPreferencesKey("show_grid")
    val SPEED_MULTIPLIER = floatPreferencesKey("speed_multiplier")
    val SPEED_RULES_RAW = stringPreferencesKey("speed_rules_v2")
  }

  val settingsFlow: Flow<CameraSettingsState> =
    context.settingsDataStore.data.map { prefs ->
      CameraSettingsState(
        shootingMode =
          prefs[Keys.SHOOTING_MODE]?.let { runCatching { ShootingMode.valueOf(it) }.getOrNull() }
            ?: ShootingMode.SINGLE,
        intervalUs =
          (prefs[Keys.INTERVAL_US] ?: 1_000_000L)
            .coerceIn(IntervalBounds.MIN_INTERVAL_US, IntervalBounds.MAX_INTERVAL_US),
        maxDurationSeconds = prefs[Keys.MAX_DURATION_SEC] ?: 0L,
        orientationLock =
          prefs[Keys.ORIENTATION_LOCK]?.let {
            runCatching { OrientationLock.valueOf(it) }.getOrNull()
          } ?: OrientationLock.PORTRAIT,
        exposureCompensationIndex = prefs[Keys.EXPOSURE_COMP] ?: 0,
        isShutterManual = prefs[Keys.SHUTTER_MANUAL] ?: true,
        shutterSpeedNs = prefs[Keys.SHUTTER_NS] ?: 2_000_000L,
        isIsoManual = prefs[Keys.ISO_MANUAL] ?: false,
        isoValue = prefs[Keys.ISO_VALUE] ?: 200,
        focusMode =
          prefs[Keys.FOCUS_MODE]?.let { runCatching { FocusMode.valueOf(it) }.getOrNull() }
            ?: FocusMode.FIXED,
        manualFocusNormalized = prefs[Keys.FOCUS_MANUAL_NORM] ?: 0f,
        whiteBalanceMode =
          prefs[Keys.WB_MODE]?.let { runCatching { WhiteBalanceMode.valueOf(it) }.getOrNull() }
            ?: WhiteBalanceMode.AUTO,
        useBackCamera = prefs[Keys.USE_BACK_CAMERA] ?: true,
        showGrid = prefs[Keys.SHOW_GRID] ?: true,
        speedSensitivityMultiplier = prefs[Keys.SPEED_MULTIPLIER] ?: 1.0f,
        speedRules = prefs[Keys.SPEED_RULES_RAW]?.let(::deserializeRules) ?: defaultSpeedRules(),
      )
    }

  suspend fun save(state: CameraSettingsState) {
    context.settingsDataStore.edit { prefs ->
      prefs[Keys.SHOOTING_MODE] = state.shootingMode.name
      prefs[Keys.INTERVAL_US] = state.intervalUs
      prefs[Keys.MAX_DURATION_SEC] = state.maxDurationSeconds
      prefs[Keys.ORIENTATION_LOCK] = state.orientationLock.name
      prefs[Keys.EXPOSURE_COMP] = state.exposureCompensationIndex
      prefs[Keys.SHUTTER_MANUAL] = state.isShutterManual
      prefs[Keys.SHUTTER_NS] = state.shutterSpeedNs
      prefs[Keys.ISO_MANUAL] = state.isIsoManual
      prefs[Keys.ISO_VALUE] = state.isoValue
      prefs[Keys.FOCUS_MODE] = state.focusMode.name
      prefs[Keys.FOCUS_MANUAL_NORM] = state.manualFocusNormalized
      prefs[Keys.WB_MODE] = state.whiteBalanceMode.name
      prefs[Keys.USE_BACK_CAMERA] = state.useBackCamera
      prefs[Keys.SHOW_GRID] = state.showGrid
      prefs[Keys.SPEED_MULTIPLIER] = state.speedSensitivityMultiplier
      prefs[Keys.SPEED_RULES_RAW] = serializeRules(state.speedRules)
    }
  }

  private fun serializeRules(rules: List<SpeedRule>): String {
    return rules.joinToString(";") { r ->
      listOf(
          r.id,
          r.label.replace(";", " ").replace("|", " "),
          r.minSpeedKmh.toString(),
          r.maxSpeedKmh?.toString() ?: "",
          r.intervalUs?.toString() ?: "",
          r.isStandby.toString(),
        )
        .joinToString("|")
    }
  }

  private fun deserializeRules(raw: String): List<SpeedRule> {
    if (raw.isBlank()) return defaultSpeedRules()
    return runCatching {
        raw.split(";").mapNotNull { entry ->
          val parts = entry.split("|")
          if (parts.size < 6) return@mapNotNull null
          SpeedRule(
            id = parts[0],
            label = parts[1],
            minSpeedKmh = parts[2].toFloat(),
            maxSpeedKmh = parts[3].takeIf { it.isNotBlank() }?.toFloat(),
            intervalUs = parts[4].takeIf { it.isNotBlank() }?.toLong(),
            isStandby = parts[5].toBoolean(),
          )
        }
      }
      .getOrNull()
      ?.takeIf { it.isNotEmpty() } ?: defaultSpeedRules()
  }
}
