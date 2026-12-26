package com.example.camera

import android.content.Context
import android.util.Log
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.util.concurrent.TimeUnit

private const val CAMERA_TAG = "ClothingCameraPreview"

@Composable
fun ClothingCameraPreview(
    lensFacing: Int,
    flashSetting: CameraFlashSetting,
    onImageCaptureReady: (ImageCapture?) -> Unit,
    onCameraError: (String) -> Unit,
    onTapFocusPoint: (Float, Float) -> Unit,
    fallbackInitError: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val previewView = remember(context) {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    var activeImageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }

    LaunchedEffect(activeImageCapture, flashSetting) {
        activeImageCapture?.flashMode = flashSetting.toCameraXMode()
    }

    DisposableEffect(context, lifecycleOwner, lensFacing) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        var boundProvider: ProcessCameraProvider? = null

        val listener = Runnable {
            try {
                val cameraProvider = cameraProviderFuture.get()
                boundProvider = cameraProvider

                val requestedSelector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                val resolvedSelector = when {
                    cameraProvider.hasCamera(requestedSelector) -> requestedSelector
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> {
                        onImageCaptureReady(null)
                        onCameraError(fallbackInitError)
                        return@Runnable
                    }
                }

                val preview = Preview.Builder().build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }

                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(flashSetting.toCameraXMode())
                    .build()

                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    resolvedSelector,
                    preview,
                    imageCapture,
                )

                activeCamera = camera
                activeImageCapture = imageCapture
                onImageCaptureReady(imageCapture)
            } catch (e: Exception) {
                Log.e(CAMERA_TAG, "Failed to bind CameraX use cases", e)
                onImageCaptureReady(null)
                onCameraError(fallbackInitError)
            }
        }

        cameraProviderFuture.addListener(listener, mainExecutor)

        onDispose {
            activeImageCapture = null
            activeCamera = null
            onImageCaptureReady(null)
            try {
                boundProvider?.unbindAll()
            } catch (e: Exception) {
                Log.w(CAMERA_TAG, "Failed to unbind camera provider on dispose", e)
            }
        }
    }

    AndroidView(
        factory = {
            previewView.setOnTouchListener { view, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    val camera = activeCamera
                    if (camera != null) {
                        val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        camera.cameraControl.startFocusAndMetering(action)
                        onTapFocusPoint(event.x, event.y)
                    }
                    view.performClick()
                }
                true
            }
            previewView
        },
        modifier = modifier,
    )
}

fun captureGarmentPhoto(
    context: Context,
    imageCapture: ImageCapture,
    outputFile: File,
    onSaved: (File) -> Unit,
    onError: (ImageCaptureException) -> Unit,
) {
    val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                onSaved(outputFile)
            }

            override fun onError(exception: ImageCaptureException) {
                Log.e(CAMERA_TAG, "Image capture failed: ${exception.message}", exception)
                onError(exception)
            }
        },
    )
}
