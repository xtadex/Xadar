package com.xadar.app.ui

import android.hardware.camera2.CameraCharacteristics
import androidx.camera.camera2.interop.cameraCharacteristics
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xadar.app.geo.Lens
import kotlinx.coroutines.CancellationException

/** Live picture from the rear camera, filling the space it is given. [onPicture] tells whether there is one. */
@Composable
fun CameraView(onLens: (Lens) -> Unit, onPicture: (Boolean) -> Unit, onError: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // A TextureView, because the default surface is out of reach for the blur behind the controls.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    AndroidView({ view }, modifier)
    DisposableEffect(owner) {
        val observer = Observer<PreviewView.StreamState> { onPicture(it == PreviewView.StreamState.STREAMING) }
        view.previewStreamState.observe(owner, observer)
        onDispose { view.previewStreamState.removeObserver(observer) }
    }
    LaunchedEffect(owner) {
        try {
            val provider = ProcessCameraProvider.awaitInstance(context)
            val preview = Preview.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                        .build(),
                )
                .build()
            preview.surfaceProvider = view.surfaceProvider
            provider.unbindAll()
            val camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            val size = preview.resolutionInfo?.resolution
            val aspect = if (size == null) 16.0 / 9.0
            else maxOf(size.width, size.height).toDouble() / minOf(size.width, size.height)
            onLens(readLens(camera.cameraInfo, aspect))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onError()
        }
    }
}

private fun readLens(info: CameraInfo, aspect: Double): Lens {
    val c = info.cameraCharacteristics
    val orientation = c.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
    val typical = Lens.TYPICAL.copy(imageAspect = aspect, sensorOrientation = orientation)
    val focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
    val chip = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
    val pixels = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
    val active = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
    if (focal == null || chip == null || pixels == null || active == null || pixels.width == 0 || pixels.height == 0) {
        return typical
    }
    // The physical size covers the whole chip, but pictures only use the active part of it.
    val w = chip.width.toDouble() * active.width() / pixels.width
    val h = chip.height.toDouble() * active.height() / pixels.height
    val lens = typical.copy(focalMm = focal.toDouble(), sensorLongMm = maxOf(w, h), sensorShortMm = minOf(w, h))
    // Some devices report nonsense; no main camera is outside roughly 30 to 110 degrees.
    return if (focal > 0 && lens.sensorLongMm / focal in 0.5..2.9) lens else typical
}
