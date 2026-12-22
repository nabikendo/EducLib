package com.example.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.Appearance
import com.example.ui.theme.EducColors

/*
 * Liquid Glass.
 *
 * O HIG separa duas camadas: o conteúdo (listas, capas, texto) e a camada funcional que flutua sobre
 * ele. O vidro só existe na camada funcional (liquid-glass.md › The two layers). O conteúdo é marcado
 * com glassSource(), e cada barra usa glass(), que redesenha o que passa por baixo dela.
 *
 * - Android 13 ou mais novo: desfoque leve e uma lente na borda, que curva o conteúdo como vidro
 *   grosso e separa um pouco as cores.
 * - Android 12: só o desfoque.
 * - Antes disso, na economia de bateria, com texto de alto contraste ou com "Reduzir transparência"
 *   ligado: superfície opaca, com a mesma forma e a mesma hierarquia.
 */

@Stable
class GlassState internal constructor(internal val sourceLayer: GraphicsLayer) {
    internal var sourceOrigin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassState(): GlassState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassState(layer) }
}

/** Marca a camada de conteúdo que aparece por baixo do vidro. */
fun Modifier.glassSource(state: GlassState): Modifier = this
    .onGloballyPositioned { state.sourceOrigin = it.positionInWindow() }
    .drawWithContent {
        state.sourceLayer.record { this@drawWithContent.drawContent() }
        drawLayer(state.sourceLayer)
    }

/** true quando a barra deve ser opaca, por escolha da pessoa ou por condição do aparelho. */
@Composable
internal fun rememberOpaqueGlass(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var saving by remember { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: android.content.Intent?) {
                saving = power?.isPowerSaveMode == true
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context, receiver, android.content.IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    val highContrast = remember(context) {
        Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1
    }
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || saving || highContrast || Appearance.reduceTransparency
}

/** Lente de borda: perto do contorno, busca a imagem mais para dentro, como a quina de um vidro. */
private const val LENS = """
uniform shader content;
uniform float2 size;
uniform float pad;
uniform float radius;
uniform float edge;
uniform float bend;

float sd(float2 p, float2 b) {
    float2 q = abs(p) - b + radius;
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
}

half4 main(float2 xy) {
    float2 b = size * 0.5;
    float2 p = xy - pad - b;
    float inside = -sd(p, b);
    if (inside <= 0.0 || inside >= edge) return content.eval(xy);
    float t = 1.0 - inside / edge;
    float2 n = float2(sd(p + float2(1.0, 0.0), b) - sd(p - float2(1.0, 0.0), b),
                      sd(p + float2(0.0, 1.0), b) - sd(p - float2(0.0, 1.0), b));
    n = n / max(length(n), 0.001);
    float2 shift = n * (1.0 - sqrt(max(1.0 - t * t, 0.0))) * bend;
    half4 c = content.eval(xy - shift);
    c.r = content.eval(xy - shift * 0.90).r;
    c.b = content.eval(xy - shift * 1.10).b;
    return c;
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun lensEffect(size: Size, pad: Float, radius: Float, edge: Float, bend: Float, blur: RenderEffect): RenderEffect {
    val shader = RuntimeShader(LENS).apply {
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("pad", pad)
        setFloatUniform("radius", radius)
        setFloatUniform("edge", edge)
        setFloatUniform("bend", bend)
    }
    return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"), blur)
}

/**
 * Vidro para uma peça da camada funcional. Texto e ícones sobre ele ficam em tinta; a cor de destaque
 * só aparece no item selecionado.
 */
@Composable
fun Modifier.glass(state: GlassState, shape: Shape): Modifier {
    val backdrop = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val opaque = rememberOpaqueGlass()
    val dark = EducColors.current.isDark
    val surface = EducColors.current.surface
    val shade = Color.Black.copy(alpha = if (dark) 0.7f else 0.35f)
    return this
        .shadow(elevation = 14.dp, shape = shape, clip = false, ambientColor = shade, spotColor = shade)
        .onGloballyPositioned { origin = it.positionInWindow() }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }
            val pad = 28.dp.toPx()
            val hairline = 1.dp.toPx()
            if (!opaque && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && size.minDimension > 0f) {
                val blurPx = 9.dp.toPx()
                val blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                val radius = (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
                val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    lensEffect(size, pad, radius, edge = minOf(22.dp.toPx(), size.minDimension / 2), bend = 26.dp.toPx(), blur = blur)
                } else blur
                backdrop.renderEffect = effect.asComposeRenderEffect()
                // O material da Apple também dá um pouco de vida à cor que passa por baixo.
                backdrop.colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.4f) })
            }
            // Luz vindo do alto à esquerda, com um reflexo menor na quina oposta.
            val rim = Brush.linearGradient(
                0f to Color.White.copy(alpha = if (dark) 0.42f else 0.95f),
                0.45f to Color.White.copy(alpha = if (dark) 0.06f else 0.25f),
                1f to Color.White.copy(alpha = if (dark) 0.22f else 0.70f),
                start = Offset.Zero, end = Offset(size.width, size.height)
            )
            val contour = Color.Black.copy(alpha = if (dark) 0.45f else 0.10f)
            onDrawWithContent {
                if (opaque) {
                    drawPath(path, surface)
                } else {
                    val shift = origin - state.sourceOrigin
                    backdrop.record(size = IntSize((size.width + 2 * pad).toInt(), (size.height + 2 * pad).toInt())) {
                        drawRect(EducColors.current.paper)
                        translate(pad - shift.x, pad - shift.y) { drawLayer(state.sourceLayer) }
                    }
                    clipPath(path) { translate(-pad, -pad) { drawLayer(backdrop) } }
                    // O preenchimento garante a leitura mesmo com uma capa preta passando por baixo.
                    drawPath(path, surface.copy(alpha = if (dark) 0.66f else 0.70f))
                }
                drawPath(path, contour, style = Stroke(width = hairline))
                if (!opaque) clipPath(path) { drawPath(path, rim, style = Stroke(width = hairline * 2.5f)) }
                drawContent()
            }
        }
}
