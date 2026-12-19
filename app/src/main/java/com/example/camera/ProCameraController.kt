package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.util.Range
import android.util.Rational
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.model.CameraHardwareCapabilities
import com.example.model.CameraSettingsState
import com.example.model.FocusMode
import com.example.model.IntervalBounds
import com.example.model.LiveCaptureMetrics
import com.example.model.ShootingMode
import com.example.model.WhiteBalanceMode
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Wraps CameraX Preview + still-only ImageCapture + high-speed ImageAnalysis stream (for 5..60 fps
 * continuous/speed-triggered capture) with Camera2Interop manual shutter, ISO, EV, AF/MF, and AWB.
 */
@OptIn(ExperimentalCamera2Interop::class)
class ProCameraController(private val context: Context) {

  private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()
  private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
  private var cameraProvider: ProcessCameraProvider? = null
  private var camera: Camera? = null
  private var imageCapture: ImageCapture? = null
  private var imageAnalysis: ImageAnalysis? = null
  private var previewViewRef: PreviewView? = null
  private var supportedFpsRanges: List<Range<Int>> = emptyList()

  @Volatile private var streamFrameConsumer: ((Bitmap, Long) -> Unit)? = null
  @Volatile private var streamIntervalNs: Long = 16_667_000L
  @Volatile private var lastStreamEmitNs: Long = 0L

  private val _capabilities = MutableStateFlow(CameraHardwareCapabilities())
  val capabilities: StateFlow<CameraHardwareCapabilities> = _capabilities.asStateFlow()

  private val _liveMetrics = MutableStateFlow(LiveCaptureMetrics())
  val liveMetrics: StateFlow<LiveCaptureMetrics> = _liveMetrics.asStateFlow()

  private val _isCameraReady = MutableStateFlow(false)
  val isCameraReady: StateFlow<Boolean> = _isCameraReady.asStateFlow()

  private val sessionCaptureCallback =
    object : CameraCaptureSession.CaptureCallback() {
      override fun onCaptureCompleted(
        session: CameraCaptureSession,
        request: CaptureRequest,
        result: TotalCaptureResult,
      ) {
        _liveMetrics.value =
          LiveCaptureMetrics(
            exposureTimeNs = result.get(TotalCaptureResult.SENSOR_EXPOSURE_TIME),
            iso = result.get(TotalCaptureResult.SENSOR_SENSITIVITY),
            aperture = result.get(TotalCaptureResult.LENS_APERTURE),
            focalLengthMm = result.get(TotalCaptureResult.LENS_FOCAL_LENGTH),
            focusDistanceDiopters = result.get(TotalCaptureResult.LENS_FOCUS_DISTANCE),
            afState = result.get(TotalCaptureResult.CONTROL_AF_STATE),
            aeState = result.get(TotalCaptureResult.CONTROL_AE_STATE),
            awbState = result.get(TotalCaptureResult.CONTROL_AWB_STATE),
          )
      }
    }

  fun bindCamera(
    lifecycleOwner: LifecycleOwner,
    previewView: PreviewView,
    settings: CameraSettingsState,
    targetRotation: Int,
    onError: (String) -> Unit,
  ) {
    previewViewRef = previewView
    val providerFuture = ProcessCameraProvider.getInstance(context)
    providerFuture.addListener(
      {
        try {
          val provider = providerFuture.get()
          cameraProvider = provider

          val selector =
            if (settings.useBackCamera) CameraSelector.DEFAULT_BACK_CAMERA
            else CameraSelector.DEFAULT_FRONT_CAMERA

          val previewBuilder = Preview.Builder()
          Camera2Interop.Extender(previewBuilder)
            .setSessionCaptureCallback(sessionCaptureCallback)
          val preview = previewBuilder.build().apply {
            surfaceProvider = previewView.surfaceProvider
          }

          val capture =
            ImageCapture.Builder()
              .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
              .setTargetRotation(targetRotation)
              .setJpegQuality(95)
              .build()
          imageCapture = capture

          val analysisResolution =
            ResolutionSelector.Builder()
              .setResolutionStrategy(
                ResolutionStrategy(
                  Size(1280, 720),
                  ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                )
              )
              .build()

          val analysis =
            ImageAnalysis.Builder()
              .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
              .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
              .setResolutionSelector(analysisResolution)
              .setTargetRotation(targetRotation)
              .build()

          analysis.setAnalyzer(analysisExecutor) { imageProxy ->
            val consumer = streamFrameConsumer
            if (consumer != null) {
              val nowNs = System.nanoTime()
              if (lastStreamEmitNs == 0L || nowNs - lastStreamEmitNs >= streamIntervalNs) {
                lastStreamEmitNs = nowNs
                val bmp = imageProxyToRotatedBitmap(imageProxy)
                if (bmp != null) {
                  consumer(bmp, System.currentTimeMillis())
                }
              }
            }
            imageProxy.close()
          }
          imageAnalysis = analysis

          provider.unbindAll()
          val boundCamera =
            if (provider.hasCamera(selector)) {
              provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
            } else {
              val fallback =
                if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                  CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                  CameraSelector.DEFAULT_FRONT_CAMERA
                }
              provider.bindToLifecycle(lifecycleOwner, fallback, preview, capture, analysis)
            }

          camera = boundCamera
          readCameraCapabilities(boundCamera)
          applySettings(settings)
          _isCameraReady.value = true
        } catch (t: Throwable) {
          _isCameraReady.value = false
          onError(t.message ?: "カメラ初期化に失敗しました")
        }
      },
      ContextCompat.getMainExecutor(context),
    )
  }

  fun updateTargetRotation(rotation: Int) {
    imageCapture?.targetRotation = rotation
    imageAnalysis?.targetRotation = rotation
  }

  fun startHighSpeedStream(intervalUs: Long, onFrame: (Bitmap, Long) -> Unit) {
    streamIntervalNs = (intervalUs.coerceAtLeast(IntervalBounds.MIN_INTERVAL_US)) * 1000L
    lastStreamEmitNs = 0L
    streamFrameConsumer = onFrame
  }

  fun updateHighSpeedInterval(intervalUs: Long) {
    streamIntervalNs = (intervalUs.coerceAtLeast(IntervalBounds.MIN_INTERVAL_US)) * 1000L
  }

  fun stopHighSpeedStream() {
    streamFrameConsumer = null
    lastStreamEmitNs = 0L
  }

  private fun readCameraCapabilities(boundCamera: Camera) {
    val exposureState = boundCamera.cameraInfo.exposureState
    val evRange =
      if (exposureState.isExposureCompensationSupported) {
        exposureState.exposureCompensationRange
      } else {
        Range(0, 0)
      }
    val evStep =
      if (exposureState.isExposureCompensationSupported) {
        exposureState.exposureCompensationStep
      } else {
        Rational(1, 3)
      }

    val info2 = Camera2CameraInfo.from(boundCamera.cameraInfo)
    val isoRange =
      info2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        ?: Range(100, 3200)
    val expRange =
      info2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        ?: Range(125_000L, 500_000_000L)
    val minFocusDist =
      info2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
    val capabilitiesArray =
      info2.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
    val hasManualSensor =
      capabilitiesArray?.contains(
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR
      ) ?: false
    val focalLengths =
      info2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
    val apertures =
      info2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
    val fpsRanges =
      info2.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
        ?.toList()
        ?: emptyList()
    supportedFpsRanges = fpsRanges
    val maxFps = fpsRanges.maxOfOrNull { it.upper } ?: 30

    _capabilities.value =
      CameraHardwareCapabilities(
        evRange = evRange,
        evStep = evStep,
        isoRange = isoRange,
        exposureTimeRangeNs = expRange,
        minimumFocusDistance = minFocusDist,
        hasManualSensorControl = hasManualSensor,
        hasManualFocus = minFocusDist > 0f,
        focalLengthMm = focalLengths?.firstOrNull() ?: 4.2f,
        apertureFNumber = apertures?.firstOrNull() ?: 1.8f,
        maxSupportedFps = maxFps,
      )
  }

  fun applySettings(settings: CameraSettingsState) {
    val boundCamera = camera ?: return
    val caps = _capabilities.value

    if (!settings.isShutterManual && !settings.isIsoManual &&
      boundCamera.cameraInfo.exposureState.isExposureCompensationSupported
    ) {
      val clampedEv =
        settings.exposureCompensationIndex.coerceIn(caps.evRange.lower, caps.evRange.upper)
      boundCamera.cameraControl.setExposureCompensationIndex(clampedEv)
    }

    val optionsBuilder = CaptureRequestOptions.Builder()

    // Request high FPS range when user selects < 100ms interval (10..60 fps)
    val needsHighFps =
      settings.shootingMode != ShootingMode.SINGLE && settings.intervalUs < 100_000L
    if (needsHighFps && supportedFpsRanges.isNotEmpty()) {
      val bestRange =
        supportedFpsRanges
          .sortedWith(compareByDescending<Range<Int>> { it.upper }.thenByDescending { it.lower })
          .firstOrNull()
      bestRange?.let {
        optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it)
      }
    }

    val manualExposureActive = settings.isShutterManual || settings.isIsoManual
    if (manualExposureActive && caps.hasManualSensorControl) {
      optionsBuilder.setCaptureRequestOption(
        CaptureRequest.CONTROL_AE_MODE,
        CameraMetadata.CONTROL_AE_MODE_OFF,
      )
      val currentLiveNs = _liveMetrics.value.exposureTimeNs ?: 8_000_000L
      val currentLiveIso = _liveMetrics.value.iso ?: 200
      val targetNs =
        (if (settings.isShutterManual) settings.shutterSpeedNs else currentLiveNs).coerceIn(
          caps.exposureTimeRangeNs.lower,
          caps.exposureTimeRangeNs.upper,
        )
      val targetIso =
        (if (settings.isIsoManual) settings.isoValue else currentLiveIso).coerceIn(
          caps.isoRange.lower,
          caps.isoRange.upper,
        )
      optionsBuilder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, targetNs)
      optionsBuilder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, targetIso)
    } else {
      optionsBuilder.setCaptureRequestOption(
        CaptureRequest.CONTROL_AE_MODE,
        CameraMetadata.CONTROL_AE_MODE_ON,
      )
    }

    when (settings.focusMode) {
      FocusMode.AUTO -> {
        optionsBuilder.setCaptureRequestOption(
          CaptureRequest.CONTROL_AF_MODE,
          CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
        )
      }
      FocusMode.FIXED -> {
        if (caps.hasManualFocus) {
          optionsBuilder.setCaptureRequestOption(
            CaptureRequest.CONTROL_AF_MODE,
            CameraMetadata.CONTROL_AF_MODE_OFF,
          )
          val diopter =
            (settings.manualFocusNormalized.coerceIn(0f, 1f) * caps.minimumFocusDistance)
          optionsBuilder.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, diopter)
        } else {
          optionsBuilder.setCaptureRequestOption(
            CaptureRequest.CONTROL_AF_MODE,
            CameraMetadata.CONTROL_AF_MODE_AUTO,
          )
        }
      }
    }

    when (settings.whiteBalanceMode) {
      WhiteBalanceMode.AUTO -> {
        optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, false)
        optionsBuilder.setCaptureRequestOption(
          CaptureRequest.CONTROL_AWB_MODE,
          CameraMetadata.CONTROL_AWB_MODE_AUTO,
        )
      }
      WhiteBalanceMode.LOCK_CURRENT -> {
        optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, true)
      }
      WhiteBalanceMode.DAYLIGHT -> {
        optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, false)
        optionsBuilder.setCaptureRequestOption(
          CaptureRequest.CONTROL_AWB_MODE,
          CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT,
        )
      }
      WhiteBalanceMode.CLOUDY -> {
        optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, false)
        optionsBuilder.setCaptureRequestOption(
          CaptureRequest.CONTROL_AWB_MODE,
          CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
        )
      }
      WhiteBalanceMode.TUNGSTEN -> {
        optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, false)
        optionsBuilder.setCaptureRequestOption(
          CaptureRequest.CONTROL_AWB_MODE,
          CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT,
        )
      }
      WhiteBalanceMode.FLUORESCENT -> {
        optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, false)
        optionsBuilder.setCaptureRequestOption(
          CaptureRequest.CONTROL_AWB_MODE,
          CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT,
        )
      }
    }

    Camera2CameraControl.from(boundCamera.cameraControl)
      .setCaptureRequestOptions(optionsBuilder.build())
  }

  fun tapToFocus(x: Float, y: Float) {
    val boundCamera = camera ?: return
    val pv = previewViewRef ?: return
    val point = pv.meteringPointFactory.createPoint(x, y)
    val action =
      FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
        .setAutoCancelDuration(3, TimeUnit.SECONDS)
        .build()
    boundCamera.cameraControl.startFocusAndMetering(action)
  }

  suspend fun captureStillBitmap(): Bitmap {
    val capture = imageCapture ?: throw IllegalStateException("カメラの準備ができていません")

    return suspendCancellableCoroutine { cont ->
      capture.takePicture(
        ioExecutor,
        object : ImageCapture.OnImageCapturedCallback() {
          override fun onCaptureSuccess(image: ImageProxy) {
            try {
              val bmp = imageProxyToRotatedBitmap(image)
              image.close()
              if (bmp != null && cont.isActive) {
                cont.resume(bmp)
              } else if (cont.isActive) {
                cont.resumeWithException(IllegalStateException("画像のデコードに失敗しました"))
              }
            } catch (t: Throwable) {
              image.close()
              if (cont.isActive) cont.resumeWithException(t)
            }
          }

          override fun onError(exception: ImageCaptureException) {
            if (cont.isActive) cont.resumeWithException(exception)
          }
        },
      )
    }
  }

  private fun imageProxyToRotatedBitmap(image: ImageProxy): Bitmap? {
    val rawBitmap =
      if (image.format == android.graphics.ImageFormat.JPEG) {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
      } else {
        image.toBitmap()
      } ?: return null

    val rotationDeg = image.imageInfo.rotationDegrees
    if (rotationDeg == 0) return rawBitmap

    val matrix = Matrix().apply { postRotate(rotationDeg.toFloat()) }
    val rotated =
      Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
    if (rotated !== rawBitmap) {
      rawBitmap.recycle()
    }
    return rotated
  }

  fun shutdown() {
    stopHighSpeedStream()
    cameraProvider?.unbindAll()
    ioExecutor.shutdown()
    analysisExecutor.shutdown()
  }
}
