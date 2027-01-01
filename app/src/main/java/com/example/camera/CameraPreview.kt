@file:Suppress("DEPRECATION") // A biblioteca de leitura usa a câmera antiga do Android, que funciona em todos desde o 7.

package com.example.camera

import android.content.Context
import android.graphics.Rect
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeView
import com.journeyapps.barcodescanner.CameraPreview
import com.journeyapps.barcodescanner.DefaultDecoderFactory
import com.journeyapps.barcodescanner.camera.CameraSettings
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate

/** A câmera aberta: o que ela consegue fazer e o que a pessoa ligou. */
@Stable
internal class CameraState {
    var torch by mutableStateOf(false)
    var zoom by mutableFloatStateOf(1f)

    /** Até onde a câmera aproxima. 1 é quando ela não aproxima; null, enquanto não se sabe. */
    var maxZoom by mutableStateOf<Float?>(null)

    /** A imagem já está na tela. */
    var live by mutableStateOf(false)

    /** A câmera não abriu: outro app pode estar com ela. */
    var failed by mutableStateOf(false)
    internal var attempt by mutableIntStateOf(0)
        private set

    fun retry() { failed = false; attempt++ }
}

/** Mostra a imagem da câmera e entrega cada código lido dentro da pílula, em pixels. Os testes trocam por uma imagem parada. */
internal typealias CameraFeed = @Composable (state: CameraState, pill: IntRect, formats: Set<BarcodeFormat>, onRead: (String, BarcodeFormat?) -> Unit) -> Unit

internal val LocalCameraFeed = staticCompositionLocalOf<CameraFeed> { { state, pill, formats, onRead -> DeviceCamera(state, pill, formats, onRead) } }

@Composable
internal fun DeviceCamera(state: CameraState, pill: IntRect, formats: Set<BarcodeFormat>, onRead: (String, BarcodeFormat?) -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onRead)
    key(state.attempt) {
        val view = remember(context, formats) {
            PillCameraView(context).apply {
                decoderFactory = DefaultDecoderFactory(formats)
                // Foca sem parar. O jeito antigo refazia o foco a cada dois segundos, e a imagem pulsava.
                cameraSettings.focusMode = CameraSettings.FocusMode.CONTINUOUS
                addStateListener(object : CameraPreview.StateListener {
                    override fun previewSized() = Unit
                    override fun previewStarted() { state.live = true; zoomTo(state.zoom) { state.maxZoom = it } }
                    override fun previewStopped() { state.live = false }
                    override fun cameraError(error: Exception) { state.live = false; state.failed = true }
                    override fun cameraClosed() = Unit
                })
                decodeContinuous { result -> result.text?.trim()?.takeIf { it.isNotEmpty() }?.let { latest(it, result.barcodeFormat) } }
            }
        }
        AndroidView(factory = { view }, update = { it.pill = Rect(pill.left, pill.top, pill.right, pill.bottom) }, modifier = Modifier.fillMaxSize())
        // A câmera fica com o app só enquanto ele está na frente.
        LifecycleResumeEffect(view) {
            view.resume()
            onPauseOrDispose { view.pause() }
        }
        LaunchedEffect(view) { snapshotFlow { state.torch }.collect { view.setTorch(it) } }
        LaunchedEffect(view) {
            // Os dedos mandam dezenas de valores por segundo, e a câmera demora em cada um: só o último interessa.
            snapshotFlow { state.zoom }.conflate().collect { zoom -> view.zoomTo(zoom) { state.maxZoom = it }; delay(60) }
        }
    }
}

/** A imagem da câmera na tela inteira, com a leitura só no pedaço da pílula. */
private class PillCameraView(context: Context) : BarcodeView(context) {
    init { isUseTextureView = true } // é o que deixa a imagem entrar no desfoque e no vidro; a outra forma fica numa camada à parte

    var pill = Rect()
        set(value) {
            if (field == value) return
            field = value
            if (previewSize != null) reopen()
        }

    override fun calculateFramingRect(container: Rect, surface: Rect): Rect =
        Rect(pill).takeIf { it.intersect(container) && it.intersect(surface) } ?: super.calculateFramingRect(container, surface)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (oldw > 0 && (abs(w - oldw) > 8 || abs(h - oldh) > 8)) post(::reopen)
    }

    /** As medidas só são calculadas quando a câmera abre: se a janela girou ou a pílula mudou de lugar, ela reabre. */
    private fun reopen() { if (isActive) { pause(); resume() } }

    /** Aproxima a imagem e avisa até onde esta câmera vai. */
    fun zoomTo(zoom: Float, onMax: (Float) -> Unit) = changeCameraParameters { camera ->
        val steps = if (camera.isZoomSupported) camera.zoomRatios.orEmpty() else emptyList() // em centésimos: 100 é sem aproximar
        if (steps.isNotEmpty()) camera.zoom = steps.indices.minBy { abs(steps[it] - zoom * 100f) }
        post { onMax((steps.lastOrNull() ?: 100) / 100f) }
        camera
    }
}
