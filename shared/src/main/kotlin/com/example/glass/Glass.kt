package com.example.glass

import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EducColors
import com.example.ui.theme.EducPalette

/*
 * Liquid Glass, comum aos dois apps.
 *
 * O HIG separa duas camadas: o conteúdo (listas, capas, texto) e a camada funcional que flutua sobre
 * ele. O vidro só existe na camada funcional (liquid-glass.md › The two layers). O conteúdo é marcado
 * com glassSource(), e cada barra usa liquidGlass(), que redesenha o que passa por baixo dela com
 * desfoque e uma lente na borda. Cada plataforma diz como montar o efeito e quando a barra deve ser opaca.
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

/** Medidas da lente, em pixels. */
class LensSpec(val size: Size, val pad: Float, val radius: Float, val edge: Float, val bend: Float, val blur: Float)

/** Monta desfoque e lente nesta plataforma, ou null se ela não consegue. */
fun interface GlassEffects { fun create(spec: LensSpec): RenderEffect? }

/** Lente de borda: perto do contorno, busca a imagem mais para dentro, como a quina de um vidro. */
const val GLASS_LENS = """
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

/**
 * Vidro para uma peça da camada funcional. Texto e ícones sobre ele ficam em tinta; a cor de destaque só
 * aparece no item selecionado. [tint] colore o vidro inteiro e serve só para a ação principal da tela.
 * [veil], de 0 a 1, deixa o vidro mais denso do que o normal: é para letra miúda que passa por cima de capas.
 * [palette] é a do app; sobre a câmera o vidro é sempre o escuro.
 */
@Composable
fun Modifier.liquidGlass(
    state: GlassState, shape: Shape, opaque: Boolean, effects: GlassEffects, elevation: Dp = 14.dp, tint: Color = Color.Unspecified, veil: Float? = null,
    palette: EducPalette = EducColors.current
): Modifier {
    val backdrop = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val dark = palette.isDark
    val tinted = tint != Color.Unspecified
    val surface = if (tinted) tint else palette.surface
    // Com cor, o preenchimento é mais denso: o contraste do ícone foi medido contra a cor cheia.
    val fill = surface.copy(alpha = if (tinted) 0.86f else veil ?: if (dark) 0.62f else 0.64f)
    val shade = Color.Black.copy(alpha = if (dark) 0.7f else 0.35f)
    return this
        .shadow(elevation, shape, clip = false, ambientColor = shade, spotColor = shade)
        .onGloballyPositioned { origin = it.positionInWindow() }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }
            val pad = 28.dp.toPx()
            val hairline = 1.dp.toPx()
            var solid = opaque || size.minDimension <= 0f
            if (!solid) {
                val radius = (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
                val effect = effects.create(LensSpec(size, pad, radius, minOf(22.dp.toPx(), size.minDimension / 2), 26.dp.toPx(), 9.dp.toPx()))
                if (effect == null) solid = true else {
                    backdrop.renderEffect = effect
                    // O material da Apple também dá um pouco de vida à cor que passa por baixo.
                    backdrop.colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.4f) })
                }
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
                if (solid) drawPath(path, surface)
                else {
                    val shift = origin - state.sourceOrigin
                    backdrop.record(size = IntSize((size.width + 2 * pad).toInt(), (size.height + 2 * pad).toInt())) {
                        drawRect(palette.paper)
                        translate(pad - shift.x, pad - shift.y) { drawLayer(state.sourceLayer) }
                    }
                    clipPath(path) { translate(-pad, -pad) { drawLayer(backdrop) } }
                    // O preenchimento garante a leitura mesmo com uma capa preta passando por baixo.
                    drawPath(path, fill)
                }
                drawPath(path, contour, style = Stroke(width = hairline))
                if (!solid) clipPath(path) { drawPath(path, rim, style = Stroke(width = hairline * 2.5f)) }
                drawContent()
            }
        }
}
