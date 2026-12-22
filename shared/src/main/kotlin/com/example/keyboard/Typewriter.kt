package com.example.keyboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.KeyboardReturn
import androidx.compose.material.icons.outlined.KeyboardHide
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryOnAccent
import com.example.ui.theme.LibrarySageStrong
import kotlin.math.roundToInt
import kotlin.time.TimeSource

/** Para onde vai o que se digita. */
interface KeySink {
    fun text(value: String)
    fun backspace()
    fun enter()
    fun hide()
}

internal class KeyLook(val board: Color, val face: Color, val letter: Color, val metalLight: Color, val metalDark: Color, val shade: Float)

private val Danger = Color(0xFFC8102E)

@Composable
internal fun lookOf(theme: KeyboardTheme): KeyLook = when (theme) {
    KeyboardTheme.EBANO -> KeyLook(Color(0xFF26272B), Color(0xFF17181A), Color(0xFFF2EEE3), Color(0xFFC9CCD1), Color(0xFF5B5F66), 0.55f)
    KeyboardTheme.DESTAQUE -> KeyLook(lerp(LibrarySageStrong, Color(0xFF9A9CA3), 0.25f), LibraryForest, LibraryOnAccent, Color(0xFFE9EAEC), Color(0xFF6C7077), 0.34f)
    else -> KeyLook(Color(0xFFDADBE3), Color(0xFFF3F2F7), Color(0xFF1B1B1D), Color(0xFFD9DCDD), Color(0xFF55595C), 0.32f)
}

/** Altura total do teclado para uma largura. */
fun keyboardHeight(width: Dp): Dp = rowHeight(width) * 4 + 44.dp
private fun rowHeight(width: Dp): Dp = (minOf(width, 760.dp) / 9.4f).coerceIn(44.dp, 62.dp)

/**
 * Teclado de máquina de escrever: teclas redondas com aro de metal sobre as alavancas. A tecla afunda ao
 * tocar; segurar uma vogal mostra os acentos, e deslizar escolhe. [pressed] afunda teclas de fora, como as
 * do teclado físico no computador.
 */
@Composable
fun TypewriterKeyboard(
    theme: KeyboardTheme,
    sink: KeySink,
    modifier: Modifier = Modifier,
    startWithSymbols: Boolean = false,
    startUppercase: Boolean = false,
    pressed: Set<String> = emptySet()
) {
    val look = lookOf(theme)
    var onSymbols by remember(startWithSymbols) { mutableStateOf(startWithSymbols) }
    var caps by remember(startUppercase) { mutableStateOf(if (startUppercase) Caps.ONCE else Caps.OFF) }
    var lastShift by remember { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    var bubble by remember { mutableStateOf<Bubble?>(null) }
    val density = LocalDensity.current

    BoxWithConstraints(modifier.fillMaxWidth().background(look.board), contentAlignment = Alignment.TopCenter) {
        val total = minOf(maxWidth, 760.dp)
        val rowH = rowHeight(maxWidth)
        val width = with(density) { total.toPx() }
        val top = with(density) { 26.dp.toPx() }
        val rowPx = with(density) { rowH.toPx() }
        val rows = if (onSymbols) symbols else letters
        val placed = remember(onSymbols, width, rowPx) { placeKeys(rows, width, top, rowPx) }
        Box(Modifier.widthIn(max = total).fillMaxWidth().height(rowH * 4 + 44.dp)) {
            Canvas(Modifier.fillMaxSize()) { drawMechanism(look, placed, rowPx) }
            placed.forEach { p ->
                key(onSymbols, p.key.label) {
                    fun act(text: String = p.key.label) {
                        when (p.key.kind) {
                            KeyKind.TEXT -> { sink.text(caps.apply(text)); caps = caps.afterLetter() }
                            KeyKind.SPACE -> sink.text(" ")
                            KeyKind.DELETE -> sink.backspace()
                            KeyKind.ENTER -> sink.enter()
                            KeyKind.HIDE -> sink.hide()
                            KeyKind.LAYER -> onSymbols = !onSymbols
                            KeyKind.SHIFT -> {
                                caps = caps.tapped(quickly = (lastShift?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE) < 400)
                                lastShift = TimeSource.Monotonic.markNow()
                            }
                        }
                    }
                    KeyCap(
                        p, look, caps,
                        down = p.key.label in pressed || (p.key.kind == KeyKind.SHIFT && caps != Caps.OFF),
                        onTap = { act(it) }, onBubble = { bubble = it }
                    )
                }
            }
            bubble?.let { b -> Choices(b, look, caps, width) }
        }
    }
}

/** As opções abertas sobre uma tecla segurada e qual delas está sob o dedo. */
internal data class Bubble(val rect: Rect, val options: String, val index: Int)

@Composable
private fun KeyCap(p: PlacedKey, look: KeyLook, caps: Caps, down: Boolean, onTap: (String) -> Unit, onBubble: (Bubble?) -> Unit) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var held by remember { mutableStateOf(false) }
    val tap by rememberUpdatedState(onTap)
    val sink by animateFloatAsState(if (held || down) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 1400f), label = "tecla")
    val k = p.key
    val face = if (k.kind == KeyKind.DELETE) Danger else look.face
    val ink = if (k.kind == KeyKind.DELETE) Color.White else look.letter
    Box(
        Modifier
            .offset { IntOffset(p.rect.left.roundToInt(), p.rect.top.roundToInt()) }
            .size(with(density) { p.rect.width.toDp() }, with(density) { p.rect.height.toDp() })
            .testTag("tecla_${k.spoken}")
            .semantics {
                role = Role.Button
                contentDescription = if (k.kind == KeyKind.TEXT) caps.apply(k.spoken) else k.spoken
                onClick { tap(k.label); true }
            }
            .pointerInput(k) {
                awaitEachGesture {
                    val first = awaitFirstDown()
                    first.consume()
                    held = true
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    var options: Bubble? = null
                    var repeated = false
                    try {
                        val hold = if (k.kind == KeyKind.DELETE) 420L else 330L
                        // O prazo conta desde o toque: o tremor do dedo gera eventos e não pode reiniciá-lo.
                        var due = hold
                        var elapsed = 0L
                        while (true) {
                            val event = if (options == null && (k.more.isNotEmpty() || k.kind == KeyKind.DELETE)) withTimeoutOrNull((due - elapsed).coerceAtLeast(1L)) { awaitPointerEvent(PointerEventPass.Main) } else awaitPointerEvent(PointerEventPass.Main)
                            if (event == null) {
                                elapsed = due
                                if (k.kind == KeyKind.DELETE) { tap(k.label); repeated = true; due += 55L }
                                else { options = Bubble(p.rect, k.more, 0); onBubble(options) }
                                continue
                            }
                            val change = event.changes.firstOrNull { it.id == first.id } ?: break
                            change.consume()
                            elapsed = maxOf(elapsed, change.uptimeMillis - first.uptimeMillis)
                            options?.let { b ->
                                val moved = ((change.position.x - first.position.x) / p.rect.width).roundToInt() * b.direction(size.width.toFloat())
                                val next = b.copy(index = moved.coerceIn(0, b.options.lastIndex))
                                if (next != b) { options = next; onBubble(next) }
                            }
                            if (!change.pressed) {
                                val picked = options
                                if (picked != null) tap(picked.options[picked.index].toString()) else if (!repeated) tap(k.label)
                                break
                            }
                        }
                    } finally { held = false; onBubble(null) }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = 4.dp.toPx() * sink }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { drawKey(look, lerp(face, Color.Black, 0.16f * sink), sink) }
            when (k.kind) {
                KeyKind.SHIFT -> Canvas(Modifier.size(22.dp)) { drawShift(ink, caps) }
                KeyKind.DELETE -> Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
                KeyKind.ENTER -> Icon(Icons.AutoMirrored.Outlined.KeyboardReturn, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                KeyKind.HIDE -> Icon(Icons.Outlined.KeyboardHide, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
                KeyKind.SPACE -> Unit
                // O tamanho acompanha a tecla, não o ajuste de fonte: a letra maior não caberia no aro.
                else -> Text(
                    if (k.kind == KeyKind.TEXT) (if (caps == Caps.OFF) k.label else k.label.uppercase()) else k.label,
                    style = TextStyle(color = ink, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = with(density) { (p.rect.height * if (k.kind == KeyKind.TEXT) 0.50f else 0.36f).toSp() }),
                    maxLines = 1, softWrap = false
                )
            }
        }
    }
}

/** Perto da borda direita as opções abrem para a esquerda, e o dedo desliza para lá. */
private fun Bubble.opensLeft(width: Float): Boolean = rect.left + rect.width * options.length > width
private fun Bubble.direction(@Suppress("UNUSED_PARAMETER") keyWidth: Float): Int = if (flipped) -1 else 1
private val Bubble.flipped: Boolean get() = opensLeft(rect.width * 10.6f)

@Composable
private fun Choices(b: Bubble, look: KeyLook, caps: Caps, width: Float) {
    val density = LocalDensity.current
    val w = b.rect.width
    val total = w * b.options.length
    val left = (if (b.flipped) b.rect.right - total else b.rect.left).coerceIn(0f, (width - total).coerceAtLeast(0f))
    Box(
        Modifier
            .offset { IntOffset(left.roundToInt(), (b.rect.top - b.rect.height * 1.12f).roundToInt()) }
            .size(with(density) { total.toDp() }, with(density) { b.rect.height.toDp() })
            .clip(RoundedCornerShape(50))
            .background(look.metalLight)
    ) {
        b.options.forEachIndexed { i, c ->
            val slot = if (b.flipped) b.options.lastIndex - i else i
            val active = i == b.index
            Box(
                Modifier.offset { IntOffset((slot * w).roundToInt(), 0) }.size(with(density) { w.toDp() }, with(density) { b.rect.height.toDp() }).clip(RoundedCornerShape(50))
                    .background(if (active) LibraryForest else Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                Text(caps.apply(c.toString()), style = TextStyle(color = if (active) LibraryOnAccent else Color(0xFF1B1B1D), fontFamily = FontFamily.Serif, fontSize = with(density) { (b.rect.height * 0.5f).toSp() }))
            }
        }
    }
}

internal fun DrawScope.drawKey(look: KeyLook, face: Color, sink: Float) {
    val r = size.height / 2
    val round = CornerRadius(r)
    // Sombra: encolhe quando a tecla afunda.
    val drop = (5.dp.toPx()) * (1f - 0.7f * sink)
    drawRoundRect(Color.Black.copy(alpha = 0.10f + look.shade * 0.3f), Offset(0f, drop), size, round)
    drawRoundRect(Brush.verticalGradient(listOf(look.metalLight, look.metalDark, lerp(look.metalLight, look.metalDark, 0.35f))), Offset.Zero, size, round)
    val ring = size.height * 0.075f
    drawRoundRect(look.metalDark, Offset(ring * 0.8f, ring * 0.8f), Size(size.width - ring * 1.6f, size.height - ring * 1.6f), CornerRadius(r - ring * 0.8f))
    drawRoundRect(
        Brush.verticalGradient(listOf(lerp(face, Color.Black, 0.10f), face, lerp(face, Color.White, 0.10f))),
        Offset(ring * 1.25f, ring * 1.25f), Size(size.width - ring * 2.5f, size.height - ring * 2.5f), CornerRadius(r - ring * 1.25f)
    )
    drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(ring * 0.25f, ring * 0.25f), Size(size.width - ring * 0.5f, size.height - ring * 0.5f), CornerRadius(r), style = Stroke(ring * 0.22f))
}

private fun DrawScope.drawShift(ink: Color, caps: Caps) {
    val w = size.width; val h = size.height
    val arrow = Path().apply {
        moveTo(w * 0.5f, h * 0.06f); lineTo(w * 0.94f, h * 0.50f); lineTo(w * 0.69f, h * 0.50f); lineTo(w * 0.69f, h * 0.80f)
        lineTo(w * 0.31f, h * 0.80f); lineTo(w * 0.31f, h * 0.50f); lineTo(w * 0.06f, h * 0.50f); close()
    }
    if (caps != Caps.OFF) drawPath(arrow, ink)
    drawPath(arrow, ink, style = Stroke(w * 0.085f, join = StrokeJoin.Round))
    if (caps == Caps.LOCKED) drawLine(ink, Offset(w * 0.31f, h * 0.95f), Offset(w * 0.69f, h * 0.95f), w * 0.1f, StrokeCap.Round)
}

/** As alavancas: hastes das teclas e o pente de ganchos no alto, com a sombra que dá profundidade. */
private fun DrawScope.drawMechanism(look: KeyLook, keys: List<PlacedKey>, rowH: Float) {
    val bar = 3.6.dp.toPx()
    drawRect(Brush.radialGradient(listOf(Color.Black.copy(alpha = look.shade), Color.Transparent), Offset(size.width / 2, size.height * 0.45f), size.width * 0.52f))
    fun rod(x: Float, y0: Float, y1: Float, thick: Float = bar) {
        drawLine(Color.Black.copy(alpha = 0.18f), Offset(x + thick * 0.9f, y0 + thick), Offset(x + thick * 0.9f, y1 + thick), thick, StrokeCap.Round)
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF2B2D2E), lerp(look.metalLight, look.metalDark, 0.45f), Color(0xFF36393A)), x - thick / 2, x + thick / 2), Offset(x - thick / 2, y0), Size(thick, y1 - y0))
    }
    val text = keys.filter { it.key.kind == KeyKind.TEXT }
    val rows = text.groupBy { (it.rect.center.y / rowH).toInt() }.toSortedMap().values.toList()
    val hooks = 17
    val from = size.width * 0.20f
    val step = size.width * 0.60f / (hooks - 1)
    for (i in 0 until hooks) {
        val x = from + i * step
        val end = rows.getOrNull(i % 3)?.minByOrNull { kotlin.math.abs(it.rect.center.x - x) }?.rect?.center?.y ?: (rowH * 2)
        rod(x, 9.dp.toPx(), end)
        // O gancho entra na fenda do corpo da máquina.
        drawLine(Color(0xFF111213), Offset(x, 6.dp.toPx()), Offset(x, 15.dp.toPx()), bar * 1.9f, StrokeCap.Round)
        drawLine(lerp(look.metalLight, look.metalDark, 0.4f), Offset(x + bar * 0.25f, 9.dp.toPx()), Offset(x + bar * 0.25f, 20.dp.toPx()), bar * 0.75f, StrokeCap.Round)
    }
    text.forEach { rod(it.rect.center.x, it.rect.center.y, it.rect.center.y + rowH * 0.95f, bar * 0.9f) }
    keys.firstOrNull { it.key.kind == KeyKind.SPACE }?.rect?.let { s ->
        for (t in listOf(0.10f, 0.32f, 0.68f, 0.90f)) {
            val x = s.left + s.width * t
            rod(x, s.center.y, s.bottom + 9.dp.toPx(), bar * 0.9f)
            drawCircle(look.metalDark, bar, Offset(x, s.bottom + 10.dp.toPx()), style = Stroke(bar * 0.5f))
        }
    }
}
