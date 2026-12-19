package com.example

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.OrientationLock
import com.example.ui.CameraViewModel
import com.example.ui.screens.CameraScreen
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

  private val viewModel: CameraViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    setContent {
      MyApplicationTheme {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val lifecycleOwner = LocalLifecycleOwner.current

        var hasCameraPermission by remember {
          mutableStateOf(
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
              PackageManager.PERMISSION_GRANTED
          )
        }

        var hasLocationPermission by remember {
          mutableStateOf(checkLocationPermission())
        }

        val permissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
          ) { results ->
            hasCameraPermission =
              results[Manifest.permission.CAMERA] == true ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                  PackageManager.PERMISSION_GRANTED
            hasLocationPermission = checkLocationPermission()
            viewModel.setLocationPermission(hasLocationPermission)
          }

        val locationLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
          ) { _ ->
            hasLocationPermission = checkLocationPermission()
            viewModel.setLocationPermission(hasLocationPermission)
          }

        // Request Camera + Location on first launch if missing
        LaunchedEffect(Unit) {
          val needed = buildList {
            if (!hasCameraPermission) add(Manifest.permission.CAMERA)
            if (!hasLocationPermission) {
              add(Manifest.permission.ACCESS_FINE_LOCATION)
              add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
          }
          if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
          } else {
            viewModel.setLocationPermission(true)
          }
        }

        // Enforce strict Portrait or Landscape screen orientation lock as configured
        LaunchedEffect(uiState.settings.orientationLock) {
          requestedOrientation =
            when (uiState.settings.orientationLock) {
              OrientationLock.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
              OrientationLock.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
        }

        // Lifecycle-aware sensor & location management
        DisposableEffect(lifecycleOwner, hasLocationPermission) {
          val observer = LifecycleEventObserver { _, event ->
            when (event) {
              Lifecycle.Event.ON_RESUME -> {
                viewModel.startSensors()
                val locGranted = checkLocationPermission()
                hasLocationPermission = locGranted
                viewModel.setLocationPermission(locGranted)
              }
              Lifecycle.Event.ON_PAUSE -> {
                viewModel.stopSensors()
              }
              else -> Unit
            }
          }
          lifecycleOwner.lifecycle.addObserver(observer)
          onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        CameraScreen(
          uiState = uiState,
          hasCameraPermission = hasCameraPermission,
          hasLocationPermission = hasLocationPermission,
          onRequestCameraPermission = {
            permissionLauncher.launch(
              arrayOf(
                Manifest.permission.CAMERA,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
              )
            )
          },
          onRequestLocationPermission = {
            locationLauncher.launch(
              arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
              )
            )
          },
          viewModel = viewModel,
        )
      }
    }
  }

  private fun checkLocationPermission(): Boolean {
    val fine =
      ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarse =
      ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }
}
