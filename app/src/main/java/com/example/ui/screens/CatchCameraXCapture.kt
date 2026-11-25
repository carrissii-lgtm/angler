package com.example.ui.screens

import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.remote.recordNonFatalError
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

private const val TAG_CAMERAX = "CatchCameraX"

@Composable
fun CatchCameraXDialog(
  onPhotoCaptured: (Uri) -> Unit,
  onFallbackSystemCamera: () -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(onBack = onDismiss)

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

  var useFrontCamera by remember { mutableStateOf(false) }
  var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
  var cameraError by remember { mutableStateOf<String?>(null) }
  var isCapturing by remember { mutableStateOf(false) }
  var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
  var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

  DisposableEffect(lifecycleOwner, useFrontCamera, previewViewRef) {
    val previewView = previewViewRef
    if (previewView == null) {
      onDispose {}
    } else {
      val future = ProcessCameraProvider.getInstance(context)
      val mainExecutor = ContextCompat.getMainExecutor(context)
      var cancelled = false
      future.addListener(
        {
          if (cancelled) return@addListener
          try {
            val provider = future.get()
            boundProvider = provider
            val desiredSelector =
              if (useFrontCamera && provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                CameraSelector.DEFAULT_FRONT_CAMERA
              } else if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                CameraSelector.DEFAULT_BACK_CAMERA
              } else if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                CameraSelector.DEFAULT_FRONT_CAMERA
              } else {
                cameraError = "No camera lens detected on this device."
                return@addListener
              }

            val preview =
              Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
              }
            val capture =
              ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, desiredSelector, preview, capture)
            imageCapture = capture
            cameraError = null
          } catch (e: Exception) {
            Log.e(TAG_CAMERAX, "Failed to bind CameraX use cases", e)
            recordNonFatalError(TAG_CAMERAX, e, "CameraX bindToLifecycle failed")
            cameraError = e.localizedMessage ?: "Unable to start live camera preview."
          }
        },
        mainExecutor,
      )

      onDispose {
        cancelled = true
        try {
          boundProvider?.unbindAll()
        } catch (_: Exception) {}
      }
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      cameraExecutor.shutdown()
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
      if (cameraError == null) {
        AndroidView(
          factory = { ctx ->
            PreviewView(ctx).apply {
              scaleType = PreviewView.ScaleType.FILL_CENTER
              previewViewRef = this
            }
          },
          modifier = Modifier.fillMaxSize().testTag("camerax_preview_view"),
        )
      } else {
        Column(
          modifier = Modifier.align(Alignment.Center).padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Live camera preview unavailable",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
          )
          Text(
            text = cameraError.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.78f),
            textAlign = TextAlign.Center,
          )
          Button(
            onClick = {
              onDismiss()
              onFallbackSystemCamera()
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("camerax_system_fallback_btn"),
          ) {
            Text("Use System Camera App")
          }
          OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Cancel", color = Color.White)
          }
        }
      }

      // Top bar controls
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .align(Alignment.TopCenter),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onDismiss,
          colors =
            IconButtonDefaults.iconButtonColors(
              containerColor = Color.Black.copy(alpha = 0.55f),
              contentColor = Color.White,
            ),
          modifier = Modifier.size(48.dp).testTag("camerax_close_btn"),
        ) {
          Icon(Icons.Rounded.Close, contentDescription = "Close camera")
        }

        Surface(
          color = Color.Black.copy(alpha = 0.55f),
          shape = RoundedCornerShape(20.dp),
        ) {
          Text(
            text = "Frame Your Catch",
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          )
        }

        IconButton(
          onClick = { useFrontCamera = !useFrontCamera },
          colors =
            IconButtonDefaults.iconButtonColors(
              containerColor = Color.Black.copy(alpha = 0.55f),
              contentColor = Color.White,
            ),
          modifier = Modifier.size(48.dp).testTag("camerax_switch_lens_btn"),
        ) {
          Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch camera lens")
        }
      }

      // Bottom shutter bar
      if (cameraError == null) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .align(Alignment.BottomCenter)
              .padding(horizontal = 24.dp, vertical = 32.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilledIconButton(
            onClick = {
              val capture = imageCapture ?: return@FilledIconButton
              if (isCapturing) return@FilledIconButton
              isCapturing = true
              val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
              val outFile = File(dir, "catch_cam_${UUID.randomUUID()}.jpg")
              val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
              val mainExecutor = ContextCompat.getMainExecutor(context)

              capture.takePicture(
                outputOptions,
                cameraExecutor,
                object : ImageCapture.OnImageSavedCallback {
                  override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    mainExecutor.execute {
                      isCapturing = false
                      val savedUri =
                        FileProvider.getUriForFile(
                          context,
                          "${context.packageName}.fileprovider",
                          outFile,
                        )
                      onPhotoCaptured(savedUri)
                    }
                  }

                  override fun onError(exception: ImageCaptureException) {
                    Log.e(TAG_CAMERAX, "CameraX capture error", exception)
                    recordNonFatalError(TAG_CAMERAX, exception, "CameraX takePicture error")
                    mainExecutor.execute {
                      isCapturing = false
                      cameraError = exception.localizedMessage ?: "Failed to capture catch photo."
                    }
                  }
                },
              )
            },
            enabled = !isCapturing && imageCapture != null,
            shape = CircleShape,
            colors =
              IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier = Modifier.size(72.dp).testTag("camerax_shutter_btn"),
          ) {
            if (isCapturing) {
              CircularProgressIndicator(
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(28.dp),
                strokeWidth = 3.dp,
              )
            } else {
              Icon(
                Icons.Rounded.PhotoCamera,
                contentDescription = "Capture catch photo",
                modifier = Modifier.size(32.dp),
              )
            }
          }
        }
      } else {
        Spacer(Modifier)
      }
    }
  }
}
