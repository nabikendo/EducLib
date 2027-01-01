package com.example.room

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

/** Um livro da fileira e o que dizer dele embaixo do título, como o lugar. Só é perguntado para o livro da frente. */
class SpineItem(val book: BookEntity, private val about: () -> String) { val place: String get() = about() }

/**
 * Os livros em fila, só com as lombadas. O do meio gira e mostra a capa. Arrastar passa os livros, tocar numa lombada vai
 * até ela, e tocar na capa abre a ficha. [alone] quando nenhuma outra tela desenha com o mesmo [art]. Com [arriving], a
 * fila entra deslizando até o livro da frente e avisa em [onArrived].
 */
@Composable
fun SpineRow(
    items: List<SpineItem>, art: CoverArt, startAt: Int?, animate: Boolean, onOpen: (BookEntity) -> Unit, modifier: Modifier = Modifier,
    onLook: (BookEntity) -> Unit = {}, alone: Boolean = false, ink: Color = LibraryInk, muted: Color = LibraryMuted,
    height: Dp = SPINE_ROW_HEIGHT, arriving: Boolean = false, onArrived: () -> Unit = {}
) {
    if (items.isEmpty()) return
    val scope = rememberCoroutineScope()
    // Guarda o livro, e não o número: se a fila mudar, o mesmo livro continua na frente.
    var bookId by rememberSaveable(startAt) { mutableStateOf(startAt ?: items[(items.lastIndex / 2).coerceAtMost(SPINES_BEFORE)].book.id) }
    var entering by remember { mutableStateOf(arriving && animate) }
    val turn = remember { Animatable(items.indexOfFirst { it.book.id == bookId }.minus(if (entering) SPINES_ON_ARRIVAL else 0).coerceAtLeast(0).toFloat()) }
    val row by rememberUpdatedState(items)
    val look by rememberUpdatedState(onLook); val open by rememberUpdatedState(onOpen)
    val target = items.indexOfFirst { it.book.id == bookId }.let { if (it < 0) turn.value.roundToInt().coerceIn(items.indices) else it }
    // O impulso do dedo ao soltar, em livros por segundo: a fila continua no mesmo embalo.
    val push = remember { floatArrayOf(0f) }
    LaunchedEffect(target, items.size) {
        look(items[target].book)
        // Um dedo na fila interrompe a entrada, que também termina aí.
        try { if (animate) turn.animateTo(target.toFloat(), Settle, push[0]) else turn.snapTo(target.toFloat()) }
        finally { entering = false; if (arriving) onArrived() }
        push[0] = 0f
    }
    fun go(index: Int) { row.getOrNull(index)?.let { bookId = it.book.id } }
    val shown by remember { derivedStateOf { turn.value.roundToInt().coerceIn(0, row.lastIndex) } }
    val current = items[target]
    val roomy = height >= 190.dp

    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(height).clipToBounds().testTag("spine_row")
                .onKeyEvent {
                    if (it.type != KeyEventType.KeyDown) false else when (it.key) {
                        Key.DirectionLeft -> { go(target - 1); true }
                        Key.DirectionRight -> { go(target + 1); true }
                        Key.Enter, Key.NumPadEnter -> { open(current.book); true }
                        else -> false
                    }
                }
                .focusable()
                .semantics {
                    contentDescription = listOf("Livro ${target + 1} de ${items.size}: ${current.book.title}", current.place).filter { it.isNotBlank() }.joinToString(", ")
                    onClick("Abrir a ficha") { open(current.book); true }
                    customActions = listOf(CustomAccessibilityAction("Próximo livro") { go(target + 1); true }, CustomAccessibilityAction("Livro anterior") { go(target - 1); true })
                }
                .pointerInput(Unit) {
                    val speed = VelocityTracker()
                    fun land(booksPerSecond: Float) {
                        val index = (turn.value + booksPerSecond * GLIDE_SECONDS).roundToInt().coerceIn(0, row.lastIndex)
                        if (row[index].book.id == bookId) scope.launch { turn.animateTo(index.toFloat(), Settle, booksPerSecond) } else { push[0] = booksPerSecond; go(index) }
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { speed.resetTracking() },
                        onDragEnd = { land(-speed.calculateVelocity().x / (size.height * SPINE_STEP)) },
                        onDragCancel = { land(0f) }
                    ) { change, dx ->
                        change.consume(); speed.addPosition(change.uptimeMillis, change.position)
                        scope.launch { turn.snapTo((turn.value - dx / (size.height * SPINE_STEP)).coerceIn(-.3f, row.lastIndex + .3f)) }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { at ->
                        val index = SpineLayout(row.size, turn.value, size.width.toFloat(), size.height.toFloat()).at(at.x) ?: return@detectTapGestures
                        if (row[index].book.id == bookId) open(row[index].book) else go(index)
                    }
                }
        ) {
            art.version; if (alone) art.newFrame()
            val layout = SpineLayout(items.size, turn.value, size.width, size.height)
            // O do meio por último: ao girar, ele passa na frente dos vizinhos.
            layout.visible.sortedBy { layout.openness(it) }.forEach { i -> spine(items[i].book, art, layout, i) }
        }
        // Em tela larga, as setas ficam perto do livro.
        Row(Modifier.align(Alignment.CenterHorizontally).widthIn(max = if (roomy) 560.dp else 460.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { go(target - 1) }, Modifier.size(48.dp), enabled = target > 0) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Livro anterior", tint = ink.copy(alpha = if (target > 0) 1f else .3f)) }
            AnimatedContent(
                // Na entrada o título já é o do livro da frente: os que passam não precisam ser anunciados.
                items[if (entering) target else shown], Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, contentKey = { it.book.id }, contentAlignment = Alignment.Center, label = "título do livro",
                transitionSpec = {
                    if (animate) (slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(220))) togetherWith (slideOutVertically(tween(160)) { -it / 2 } + fadeOut(tween(120)))
                    else fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                }
            ) { item ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(item.book.title, style = if (roomy) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(item.book.author, item.place).filter { it.isNotBlank() }.joinToString(" · "), style = if (roomy) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = { go(target + 1) }, Modifier.size(48.dp), enabled = target < items.lastIndex) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Próximo livro", tint = ink.copy(alpha = if (target < items.lastIndex) 1f else .3f)) }
        }
    }
}

/** A altura da fila no celular e no computador. */
val SPINE_ROW_HEIGHT = 142.dp
/** A parte da altura da fila que é o livro. */
const val SPINE_BOOK_SHARE = .86f
/** Quantos livros passam na entrada, antes de a fila parar no da frente. */
private const val SPINES_ON_ARRIVAL = 5
/** A fila abre com até tantos livros à esquerda do que está virado, para não começar com metade da tela vazia. */
private const val SPINES_BEFORE = 12
/** Quanto o dedo anda, em alturas da fileira, para passar um livro. */
private const val SPINE_STEP = .32f
/** Por quanto tempo a fila ainda desliza depois que o dedo solta. */
private const val GLIDE_SECONDS = .22f
private val Settle = spring<Float>(dampingRatio = .86f, stiffness = 210f)

/** Onde cada livro da fila fica, com o do meio aberto. Livro inteiro na altura [height]. */
internal class SpineLayout(private val count: Int, private val turn: Float, private val width: Float, height: Float) {
    val tall = height * SPINE_BOOK_SHARE
    val spine = tall * .19f
    val cover = tall * COVER_RATIO.toFloat()
    private val gap = tall * .018f

    /** 0 é só lombada; 1 é a capa de frente. */
    fun openness(i: Int): Float = (1 - abs(i - turn)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    fun angle(i: Int) = openness(i) * PI.toFloat() / 2
    fun widthOf(i: Int) = spine * cos(angle(i)) + cover * sin(angle(i)) + gap * (1 + 3 * openness(i))

    private val first = turn.toInt().coerceIn(0, count - 1)
    private val lefts: Map<Int, Float> = buildMap {
        // O ponto da fila que está no meio da tela anda junto com o dedo, do centro de um livro ao centro do próximo.
        val next = (first + 1).coerceAtMost(count - 1); val part = turn - first
        val middle = widthOf(first) / 2 + if (next == first) part * spine * 2 else (widthOf(first) + widthOf(next)) / 2 * part
        var x = width / 2 - middle
        for (i in first until count) { put(i, x); x += widthOf(i); if (x > width) break }
        x = width / 2 - middle
        for (i in first - 1 downTo 0) { x -= widthOf(i); put(i, x); if (x < 0) break }
    }
    val visible: List<Int> = lefts.filter { (i, x) -> x < width && x + widthOf(i) > 0 }.keys.toList()
    fun left(i: Int) = lefts.getValue(i)
    fun at(x: Float): Int? = visible.firstOrNull { x >= left(it) && x < left(it) + widthOf(it) }
}

private fun DrawScope.spine(book: BookEntity, art: CoverArt, l: SpineLayout, i: Int) {
    val open = l.openness(i); val a = l.angle(i)
    val x = l.left(i) + l.widthOf(i) / 2 - (l.spine * cos(a) + l.cover * sin(a)) / 2
    val hinge = x + l.spine * cos(a)
    val foot = size.height * .94f - open * size.height * .015f
    val eye = l.tall * 3.2f
    // Quem está mais longe dos olhos encolhe um pouco, em direção ao meio da altura.
    fun edge(px: Float, away: Float): Pair<Offset, Offset> { val f = eye / (eye + away); val mid = foot - l.tall / 2; return Offset(px, mid - l.tall / 2 * f) to Offset(px, mid + l.tall / 2 * f) }
    val (t0, b0) = edge(x, l.spine * sin(a)); val (t1, b1) = edge(hinge, 0f); val (t2, b2) = edge(hinge + l.cover * sin(a), l.cover * cos(a))
    fun face(image: ImageBitmap?, color: Color, shade: Float, tl: Offset, tr: Offset, br: Offset, bl: Offset) {
        val quad = floatArrayOf(tl.x, tl.y, tr.x, tr.y, br.x, br.y, bl.x, bl.y)
        val shape = Path().apply { moveTo(tl.x, tl.y); lineTo(tr.x, tr.y); lineTo(br.x, br.y); lineTo(bl.x, bl.y); close() }
        if (image == null || !drawPicture(image, quad)) drawPath(shape, color)
        if (shade > .01f) drawPath(shape, Color.Black.copy(alpha = shade))
    }
    val tone = art.tone(book)
    rotate(-3.5f * open, Offset((x + hinge + l.cover * sin(a)) / 2, foot)) {
        drawRoundRect(Color.Black.copy(alpha = .10f + .10f * open), Offset(t0.x + 2, foot - l.tall * .02f), Size(t2.x - t0.x, l.tall * .05f), CornerRadius(l.tall * .025f))
        if (cos(a) > .02f) face(art.get(book, CoverArt.Kind.SPINE), tone, .38f * sin(a), t0, t1, b1, b0)
        if (sin(a) > .02f) face(art.get(book, CoverArt.Kind.LARGE) ?: art.get(book, CoverArt.Kind.SMALL), lerp(tone, Color.Black, .1f), .45f * cos(a), t1, t2, b2, b1)
    }
}
