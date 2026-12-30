package com.example.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/*
 * Efeitos do vidro que se mexe: a gota que acompanha o dedo nas abas, peças que se juntam e se separam
 * e o desfoque gradual no topo. Adaptado do Material Glass (github.com/nazrielnr/material-glass),
 * Copyright dos autores do Material Glass, licença Apache 2.0 (http://www.apache.org/licenses/LICENSE-2.0).
 * Mudanças: só os três efeitos, reescritos sobre o vidro que este app já tinha.
 *
 * Os sombreadores pedem Android 13. Antes dele, quem chama mantém o visual de sempre.
 */

/** O que está atrás do vidro: o desenho guardado da tela e onde ele começa. */
class GlassPage(val layer: GraphicsLayer, val fill: Color, val origin: () -> Offset)

/** Uma peça de vidro, em pixels de quem a desenha. */
class GlassBody(val rect: Rect, val radius: Float, val tint: Color)

/** Guarda [page] e o que mais [extra] desenhar numa área com folga [pad] em volta da peça, e mostra pelo [effect]. */
private fun DrawScope.drawThrough(
    layer: GraphicsLayer, page: GlassPage, own: Offset, pad: Float, effect: RenderEffect, extra: DrawScope.() -> Unit = {},
) {
    val area = IntSize(ceil(size.width + 2 * pad).toInt(), ceil(size.height + 2 * pad).toInt())
    val shift = page.origin() - own
    layer.renderEffect = effect.asComposeRenderEffect()
    layer.record(size = area) {
        drawRect(page.fill)
        translate(pad + shift.x, pad + shift.y) { drawLayer(page.layer) }
        translate(pad, pad) { extra() }
    }
    translate(-pad, -pad) { drawLayer(layer) }
}

private fun RuntimeShader.box(name: String, rect: Rect, pad: Float) =
    setFloatUniform(name, rect.center.x + pad, rect.center.y + pad, rect.width / 2, rect.height / 2)

private fun RuntimeShader.color(name: String, c: Color) = setFloatUniform(name, c.red, c.green, c.blue, c.alpha)

/**
 * Desenha uma ou duas peças como um líquido só: mais perto que [reach] pixels, elas criam um pescoço e se juntam.
 * [bodies] é lido na hora de desenhar.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun Modifier.liquidBodies(
    page: GlassPage, light: Boolean, blur: Dp = 9.dp, reach: () -> Dp = { 0.dp }, shade: Float = 0f,
    bodies: DrawScope.() -> List<GlassBody>,
): Modifier {
    val layer = rememberGraphicsLayer()
    val shader = remember { RuntimeShader(BODIES) }
    var own by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { own = it.positionInWindow() }.drawBehind {
        val shapes = bodies()
        if (shapes.isEmpty() || size.minDimension < 1f) return@drawBehind
        val pad = 32.dp.toPx()
        val first = shapes[0]
        val second = shapes.getOrNull(1)
        shader.box("a", first.rect, pad)
        shader.setFloatUniform("ra", minOf(first.radius, first.rect.minDimension / 2))
        shader.color("tintA", first.tint)
        shader.box("b", second?.rect ?: Rect.Zero, pad)
        shader.setFloatUniform("rb", second?.let { minOf(it.radius, it.rect.minDimension / 2) } ?: 0f)
        shader.color("tintB", second?.tint ?: first.tint)
        shader.setFloatUniform("reach", reach().toPx().coerceAtLeast(1f))
        shader.setFloatUniform("bevel", minOf(20.dp.toPx(), shapes.maxOf { it.rect.minDimension } * 0.36f).coerceAtLeast(1f))
        shader.setFloatUniform("light", if (light) 1f else 0f)
        shader.setFloatUniform("shade", shade)
        shader.setFloatUniform("density", density)
        val radius = blur.toPx().coerceAtLeast(0.5f)
        drawThrough(
            layer, page, own, pad,
            // Os valores são copiados quando o efeito é criado, por isso ele é refeito a cada desenho.
            RenderEffect.createChainEffect(
                RenderEffect.createRuntimeShaderEffect(shader, "content"),
                RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP),
            ),
        )
    }
}

/** A gota de vidro das abas. Parada, não aparece; com o dedo segurando a barra, sobe e vai com ele. */
@Stable
class Droplet internal constructor(private val scope: CoroutineScope, internal val control: GraphicsLayer) {
    private val rise = Animatable(0f, 0.001f)
    private val center = Animatable(0f)
    private val width = Animatable(0f)
    internal val slots = mutableStateMapOf<Int, Rect>()
    internal var origin by mutableStateOf(Offset.Zero)

    /** Aba debaixo do dedo; -1 com a gota parada. */
    var over by mutableIntStateOf(-1)
        private set

    /** 0 parada, 1 no alto. Leia ao desenhar. */
    val lift get() = rise.value.coerceIn(0f, 1f)

    private fun nearest(x: Float) = slots.minByOrNull { abs(it.value.center.x - origin.x - x) }?.key ?: -1

    internal fun grab(from: Int, x: Float) {
        val start = slots[from] ?: return
        over = nearest(x)
        scope.launch { rise.animateTo(1f, spring(0.6f, 380f)) }
        scope.launch {
            if (rise.value < 0.05f) {
                center.snapTo(start.center.x - origin.x)
                width.snapTo(start.width)
            }
            follow(x)
        }
    }

    /** true quando passou para outra aba. */
    internal fun follow(x: Float): Boolean {
        val before = over
        over = nearest(x)
        val slot = slots[over] ?: return false
        val from = slots.values.minOf { it.center.x } - origin.x
        val to = slots.values.maxOf { it.center.x } - origin.x
        scope.launch { center.animateTo(x.coerceIn(from, to), spring(0.8f, 700f)) }
        scope.launch { width.animateTo(slot.width, spring(0.8f, 500f)) }
        return over != before
    }

    internal fun release(at: Int) {
        slots[at]?.let { slot ->
            scope.launch { center.animateTo(slot.center.x - origin.x, spring(0.8f, 500f)) }
            scope.launch { width.animateTo(slot.width, spring(0.8f, 500f)) }
        }
        over = -1
        scope.launch { rise.animateTo(0f, spring(1f, 700f)) }
    }

    /** Onde a gota está, em pixels da barra: do tamanho da aba em repouso e maior que a barra no alto. */
    internal fun DrawScope.rect(): Rect {
        val slot = slots.values.firstOrNull() ?: return Rect.Zero
        val up = rise.value.coerceAtLeast(0f)
        val wide = width.value + 18.dp.toPx() * up
        val tall = slot.height + minOf(slot.height * 0.6f, 26.dp.toPx()) * up
        return Rect(Offset(this@Droplet.center.value - wide / 2, slot.center.y - origin.y - tall / 2), Size(wide, tall))
    }
}

@Composable
fun rememberDroplet(): Droplet {
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    return remember(layer) { Droplet(scope, layer) }
}

/** Marca o lugar de uma aba para a gota. */
fun Modifier.dropletSlot(droplet: Droplet, index: Int): Modifier =
    onGloballyPositioned { droplet.slots[index] = Rect(it.positionInWindow(), it.size.toSize()) }

/**
 * Segurar ou arrastar na barra levanta a gota; soltar escolhe a aba debaixo dela. Um toque curto continua sendo da aba.
 * Vem antes do modificador que pinta o vidro.
 */
@Composable
fun Modifier.dropletBar(droplet: Droplet, selected: Int, enabled: Boolean, haptics: Boolean = true, onPick: (Int) -> Unit): Modifier {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    val current by rememberUpdatedState(selected)
    val pick by rememberUpdatedState(onPick)
    val feel by rememberUpdatedState(haptics)
    val haptic = LocalHapticFeedback.current
    return this
        .onGloballyPositioned { droplet.origin = it.positionInWindow() }
        .pointerInput(droplet) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val held = withTimeoutOrNull<Boolean>(HOLD_MILLIS) {
                    var answer: Boolean? = null
                    while (answer == null) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                        val moved = (change?.position ?: down.position) - down.position
                        answer = when {
                            change == null || !change.pressed -> false
                            moved.getDistance() > viewConfiguration.touchSlop -> abs(moved.x) > abs(moved.y)
                            else -> null
                        }
                    }
                    answer
                } ?: true
                if (!held) return@awaitEachGesture
                droplet.grab(current, down.position.x)
                var chosen = -1
                try {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            chosen = droplet.over
                            break
                        }
                        if (droplet.follow(change.position.x) && feel) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                } finally {
                    droplet.release(if (chosen >= 0) chosen else current)
                }
                if (chosen >= 0) pick(chosen)
            }
        }
        .drawWithContent {
            if (droplet.lift < 0.02f) drawContent() else {
                droplet.control.record { this@drawWithContent.drawContent() }
                drawLayer(droplet.control)
            }
        }
}

/** A lente da gota. Irmã da barra, desenhada depois dela, com o mesmo tamanho. */
@Composable
fun BoxScope.DropletLens(droplet: Droplet, page: GlassPage, light: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val layer = rememberGraphicsLayer()
    val shader = remember { RuntimeShader(DROPLET) }
    Box(Modifier.matchParentSize().drawBehind {
        val lift = droplet.lift
        if (lift < 0.02f) return@drawBehind
        val rect = with(droplet) { rect() }
        if (rect.width < 1f) return@drawBehind
        val pad = 28.dp.toPx()
        shader.box("box", rect, pad)
        shader.setFloatUniform("size", size.width + 2 * pad, size.height + 2 * pad)
        shader.setFloatUniform("bevel", minOf(18.dp.toPx(), rect.minDimension * 0.36f))
        shader.setFloatUniform("lift", lift)
        shader.setFloatUniform("light", if (light) 1f else 0f)
        shader.setFloatUniform("density", density)
        // A forma nasce igual ao que está embaixo; a transparência só cobre o comecinho.
        layer.alpha = (lift / 0.15f).coerceAtMost(1f)
        drawThrough(layer, page, droplet.origin, pad, RenderEffect.createRuntimeShaderEffect(shader, "content")) { drawLayer(droplet.control) }
    })
}

/**
 * O que passa por baixo do topo perde o foco aos poucos, sem uma linha onde a barra começa.
 * [strength] vai de 0 (nada) a 1 e é lido ao desenhar.
 */
@Composable
fun Modifier.progressiveBlur(page: GlassPage, enabled: Boolean, radius: Dp = 8.dp, strength: () -> Float): Modifier {
    val fades = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val tint = Brush.verticalGradient(
        0f to page.fill.copy(alpha = if (fades) 0.88f else 1f),
        0.55f to page.fill.copy(alpha = if (fades) 0.58f else 0.94f),
        1f to page.fill.copy(alpha = 0f),
    )
    val blur = if (fades && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Modifier.blurredTop(page, radius, strength) else Modifier
    return this.then(blur).drawBehind { drawRect(tint, alpha = strength().coerceIn(0f, 1f)) }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.blurredTop(page: GlassPage, radius: Dp, strength: () -> Float): Modifier {
    val layer = rememberGraphicsLayer()
    // Duas passadas, de lado e para baixo, custam bem menos que uma em duas dimensões.
    val across = remember { RuntimeShader(TOP_BLUR) }
    val down = remember { RuntimeShader(TOP_BLUR) }
    var own by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { own = it.positionInWindow() }.drawBehind {
        val amount = strength().coerceIn(0f, 1f)
        if (amount < 0.01f || size.minDimension < 1f) return@drawBehind
        across.setFloatUniform("axis", 1f, 0f)
        down.setFloatUniform("axis", 0f, 1f)
        for (shader in arrayOf(across, down)) {
            shader.setFloatUniform("size", size.width, size.height)
            shader.setFloatUniform("radius", radius.toPx() * amount)
        }
        drawThrough(
            layer, page, own, 0f,
            RenderEffect.createChainEffect(
                RenderEffect.createRuntimeShaderEffect(down, "content"),
                RenderEffect.createRuntimeShaderEffect(across, "content"),
            ),
        )
    }
}

/** Tempo que separa um toque de segurar. */
private const val HOLD_MILLIS = 180L

// BODIES: a união suave faz duas distâncias mais próximas que o alcance virarem um contorno só; a borda é um quarto de
// círculo, então a imagem entorta forte só na beirada; no tema claro, um fio cinza desenha o contorno.
// DROPLET: aumenta só o meio e, na beirada, mostra o que está em cima e embaixo da barra.
private const val ROUND_BOX = """
float roundBox(float2 p, float4 r, float radius) {
    float2 q = abs(p - r.xy) - r.zw + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - radius;
}
"""

private const val BODIES = """
uniform shader content;
uniform float4 a;
uniform float ra;
uniform float4 tintA;
uniform float4 b;
uniform float rb;
uniform float4 tintB;
uniform float reach;
uniform float bevel;
uniform float light;
uniform float shade;
uniform float density;
$ROUND_BOX
float field(float2 p) {
    float d = roundBox(p, a, ra);
    if (b.z < 0.5) return d;
    float e = roundBox(p, b, rb);
    float h = clamp(0.5 + 0.5 * (e - d) / reach, 0.0, 1.0);
    return mix(e, d, h) - reach * h * (1.0 - h);
}

half4 main(float2 xy) {
    float d = field(xy);
    float dark = shade * exp(-max(field(xy - float2(0.0, 4.0 * density)), 0.0) / (7.0 * density));
    if (d > 1.0) return half4(0.0, 0.0, 0.0, dark);

    float4 tint = tintA;
    if (b.z >= 0.5) {
        float wa = exp(-max(roundBox(xy, a, ra), 0.0) / (3.0 * density));
        float wb = exp(-max(roundBox(xy, b, rb), 0.0) / (3.0 * density));
        tint = (tintA * wa + tintB * wb) / max(wa + wb, 0.0001);
    }
    float2 n = float2(0.0);
    float edge = 0.0;
    if (d > -bevel) {
        float2 e = float2(1.5, 0.0);
        float2 g = float2(field(xy + e.xy) - field(xy - e.xy), field(xy + e.yx) - field(xy - e.yx));
        n = g / max(length(g), 0.0001);
        edge = 1.0 - clamp(-d / bevel, 0.0, 1.0);
    }
    float2 bend = -n * (1.0 - sqrt(max(1.0 - edge * edge, 0.0))) * bevel * 1.3;
    float3 color = float3(content.eval(xy + bend).rgb);
    float luma = dot(color, float3(0.2126, 0.7152, 0.0722));
    color = clamp(mix(float3(luma), color, 1.35), 0.0, 1.0);
    color = mix(color, tint.rgb, tint.a);

    float facing = abs(dot(n, normalize(float2(-0.55, -0.83))));
    float rim = 1.0 - smoothstep(0.0, 1.2 * density, -d);
    color += float3(mix(0.40, 0.85, light) * rim * (0.2 + 0.8 * facing * facing));
    float line = 1.0 - smoothstep(0.6 * density, 1.4 * density, -d);
    color = mix(color, float3(0.39, 0.45, 0.55), 0.30 * light * line);

    float cover = 1.0 - smoothstep(-1.0, 1.0, d);
    return half4(half3(clamp(color, 0.0, 1.0) * cover), cover + dark * (1.0 - cover));
}
"""

private const val DROPLET = """
uniform shader content;
uniform float4 box;
uniform float2 size;
uniform float bevel;
uniform float lift;
uniform float light;
uniform float density;
$ROUND_BOX
half4 main(float2 xy) {
    float radius = min(box.z, box.w);
    float d = roundBox(xy, box, radius);
    float dark = 0.10 * lift * exp(-max(roundBox(xy - float2(0.0, 2.0 * density), box, radius), 0.0) / (3.0 * density));
    if (d > 1.0) return half4(0.0, 0.0, 0.0, dark);

    float edge = 1.0 - clamp(-d / bevel, 0.0, 1.0);
    float2 e = float2(1.5, 0.0);
    float2 g = float2(roundBox(xy + e.xy, box, radius) - roundBox(xy - e.xy, box, radius),
                      roundBox(xy + e.yx, box, radius) - roundBox(xy - e.yx, box, radius));
    float2 n = g / max(length(g), 0.0001);
    float zoom = mix(1.0, mix(1.18, 1.0, edge), lift);
    float2 bend = n * (1.0 - sqrt(max(1.0 - edge * edge, 0.0))) * bevel * 0.45 * mix(1.0, 0.6, light) * lift;
    float2 at = clamp(box.xy + (xy - box.xy) / zoom + bend, float2(0.5), size - 0.5);
    float3 plain = float3(content.eval(at).rgb);

    float luma = dot(plain, float3(0.2126, 0.7152, 0.0722));
    float3 color = clamp(mix(float3(luma), plain, 1.3), 0.0, 1.0);
    color *= 1.0 + 0.28 * (1.0 - light);
    float facing = abs(dot(n, normalize(float2(-0.55, -0.83))));
    float rim = 1.0 - smoothstep(0.0, 1.2 * density, -d);
    color += float3(mix(0.55, 0.30, light) * rim * (0.3 + 0.7 * facing * facing));
    float line = 1.0 - smoothstep(0.8 * density, 1.6 * density, -d);
    color = mix(color, float3(0.39, 0.45, 0.55), 0.30 * light * line);
    color = mix(plain, color, lift);

    float cover = 1.0 - smoothstep(-1.0, 1.0, d);
    return half4(half3(clamp(color, 0.0, 1.0) * cover), cover + dark * (1.0 - cover));
}
"""

private const val TOP_BLUR = """
uniform shader content;
uniform float2 size;
uniform float2 axis;
uniform float radius;

half4 main(float2 xy) {
    if (xy.x < 0.0 || xy.y < 0.0 || xy.x > size.x || xy.y > size.y) return half4(0.0);
    float r = radius * (1.0 - smoothstep(0.35 * size.y, size.y, xy.y));
    if (r < 0.5) return content.eval(xy);
    half4 sum = half4(0.0);
    float total = 0.0;
    for (int i = -8; i <= 8; i++) {
        float at = float(i) / 8.0;
        float weight = exp(-4.0 * at * at);
        sum += content.eval(clamp(xy + axis * at * r, float2(0.5), size - 0.5)) * weight;
        total += weight;
    }
    return sum / total;
}
"""
