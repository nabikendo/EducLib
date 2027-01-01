package com.example.room

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.example.data.lacksAuthor
import com.example.data.BookEntity
import com.example.map.ShelfCell
import com.example.ui.bookSpineTone
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * As capas dos livros para as telas de estante. [load] devolve a foto, com mais ou menos a altura pedida em pixels.
 * [changed] é o que muda quando a foto troca sem o cadastro mudar, como no computador.
 *
 * [detail] é quantas vezes maior que o normal a tela desenha os livros: as figuras saem maiores e são guardadas em menor
 * número, para ocupar a mesma memória.
 */
@Composable
fun rememberCoverArt(changed: (BookEntity) -> Any? = { null }, detail: Float = 1f, load: suspend (BookEntity, Int) -> ImageBitmap?): CoverArt {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val scope = rememberCoroutineScope()
    val loader by rememberUpdatedState(load)
    val stamp by rememberUpdatedState(changed)
    return remember(detail) { CoverArt(measurer, scope, { stamp(it) }, detail) { book, height -> loader(book, height) } }
}

/**
 * As capas da sala, prontas para desenhar: a foto quando existe; senão, uma capa com o título. O desenho pede e segue em
 * frente com a cor do livro; a figura chega depois e a tela se refaz sozinha. No app tudo corre na thread da tela; [lock]
 * cobre os testes, em que a pintura volta em outra.
 */
@Stable
class CoverArt(
    private val measurer: TextMeasurer,
    private val scope: CoroutineScope,
    private val changed: (BookEntity) -> Any? = { null },
    private val detail: Float = 1f,
    /** A foto do livro com mais ou menos essa altura em pixels; null se não houver. */
    private val load: suspend (BookEntity, Int) -> ImageBitmap?
) {
    enum class Kind(val height: Int, val width: Int, val keep: Int) {
        SMALL(132, 90, 700), LARGE(380, 258, 70), SPINE(380, 42, 260)
    }

    private fun tall(kind: Kind) = (kind.height * detail).roundToInt()
    private fun wide(kind: Kind) = (kind.width * detail).roundToInt()
    private fun keep(kind: Kind) = (kind.keep / (detail * detail)).roundToInt()

    /** Uma figura pronta e do que ela foi feita. Sem figura, é porque não deu para fazer: não adianta tentar de novo. */
    private class Art(val stamp: String, val image: ImageBitmap?)
    private class Drawer(val max: Int) : LinkedHashMap<Int, Art>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Art>?) = size > max
    }
    private val ready = Kind.entries.associateWith { Drawer(keep(it)) }
    private val asked = Kind.entries.associateWith { HashSet<Int>() }
    private val tones = HashMap<Int, Color>()
    private val queue = LinkedHashMap<Pair<Kind, Int>, BookEntity>()
    private val fronts = HashMap<Int, Front>()
    private val toFlatten = LinkedHashMap<Int, () -> Front>()
    private var working = false
    private val lock = Any()

    /** Muda a cada leva de figuras que fica pronta. Leia ao desenhar. */
    var version by mutableIntStateOf(0)
        private set

    // A hora da última edição entra porque no computador a capa troca sem o livro mudar de caminho de foto.
    private fun stamp(book: BookEntity) = "${book.photoPath}|${book.title}|${book.author}|${book.updatedAt}|${changed(book)}"

    /** Chame ao começar cada quadro. Um quadro não pede mais figuras do que cabem guardadas; o que sobrar fica só na cor. */
    fun newFrame() = synchronized(lock) { asked.values.forEach { it.clear() } }

    fun get(book: BookEntity, kind: Kind): ImageBitmap? = synchronized(lock) {
        val had = ready.getValue(kind)[book.id]
        if (had?.stamp != stamp(book) && asked.getValue(kind).let { it.size < keep(kind) * 9 / 10 && it.add(book.id) || book.id in it }) {
            if ((kind to book.id) !in queue) { queue[kind to book.id] = book; start() }
        } else asked.getValue(kind).add(book.id)
        // Enquanto a nova não chega, vale a antiga: mudar o livro de lugar não faz a capa piscar.
        had?.image
    }

    /** A cor do livro: a média da foto, quando ela já chegou. */
    fun tone(book: BookEntity): Color = synchronized(lock) { tones[book.id] } ?: bookSpineTone(book.title, book.author)

    private fun start() { if (!working) { working = true; scope.launch { work() } } }

    private suspend fun work() {
        try {
            while (synchronized(lock) { queue.isNotEmpty() || toFlatten.isNotEmpty() }) {
                // O que está na frente dos olhos vem antes das miniaturas do resto da sala.
                val batch = synchronized(lock) { queue.entries.sortedBy { it.key.first == Kind.SMALL }.take(10).map { it.key to it.value } }
                // As fotos abrem juntas; a pintura é uma de cada vez, nesta thread.
                val photos = coroutineScope { batch.map { (name, book) -> async(Dispatchers.Default) { runCatching { load(book, tall(name.first)) }.getOrNull() } }.awaitAll() }
                batch.forEachIndexed { i, (name, book) ->
                    val kind = name.first; val photo = photos[i]
                    val art = runCatching {
                        val mean = photo?.meanColor()
                        synchronized(lock) { if (mean != null) tones[book.id] = mean else if (photo == null) tones.remove(book.id) }
                        paint(book, kind, photo)
                    }.getOrNull()
                    // Uma edição que chegou no meio do caminho continua na fila.
                    synchronized(lock) {
                        if (queue[name] === book) queue.remove(name)
                        ready.getValue(kind)[book.id] = Art(stamp(book), art)
                    }
                    yield()
                }
                if (batch.isEmpty() || synchronized(lock) { queue.isEmpty() }) while (true) {
                    val (id, make) = synchronized(lock) { toFlatten.entries.firstOrNull()?.toPair()?.also { toFlatten.remove(it.first) } } ?: break
                    val front = withContext(Dispatchers.Default) { make() }
                    synchronized(lock) { fronts[id] = front }
                }
                version++
            }
        } finally { working = false }
    }

    // ---------------------------------------------------------------- Estante achatada

    private class Front(val of: List<Any>, val covers: Int, val image: ImageBitmap?)

    /**
     * A frente da estante inteira numa figura só, para a sala vista de cima: girar a sala com milhares de livros desenha
     * uma figura por estante. null enquanto não fica pronta.
     */
    internal fun front(s: RoomShelf, color: Color, inner: Color): ImageBitmap? = synchronized(lock) {
        val faces = s.slots.flatMap { (cell, list) -> list.map { cell to it } }
        val images = faces.map { (_, slot) -> if (slot.facing) get(slot.book, Kind.SMALL) else null }
        val covers = images.count { it != null }
        val of = listOf(s.slots, color, s.foot.width, s.foot.height, s.shape.levels, s.shape.columns)
        val had = fronts[s.shelf.id]
        if ((had == null || had.of != of || (had.covers != covers && queue.isEmpty())) && s.shelf.id !in toFlatten) {
            val tones = faces.map { (_, slot) -> tone(slot.book) }
            toFlatten[s.shelf.id] = { Front(of, covers, runCatching { flatten(s, faces, images, tones, color, inner) }.getOrNull()) }
            start()
        }
        had?.takeIf { it.of == of }?.image
    }

    private fun flatten(s: RoomShelf, faces: List<Pair<ShelfCell, BookSlot>>, images: List<ImageBitmap?>, tones: List<Color>, color: Color, inner: Color): ImageBitmap {
        val scale = (FRONT_HEIGHT / s.foot.height).coerceAtMost(FRONT_HEIGHT * 2 / s.foot.width).toFloat()
        val width = (s.foot.width * scale).roundToInt().coerceAtLeast(1); val height = (s.foot.height * scale).roundToInt().coerceAtLeast(1)
        val art = ImageBitmap(width, height)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(art), Size(width.toFloat(), height.toFloat())) {
            drawRect(color)
            fun x(v: Double) = (v + s.foot.width / 2).toFloat() * scale
            fun y(v: Double) = size.height - v.toFloat() * scale
            for (level in 1..s.shape.levels) for (column in 1..s.shape.columns) s.shape.space(ShelfCell(level, column)).let { c ->
                val corner = Offset(x(c.left), y(c.top)); val area = Size((c.width * scale).toFloat(), (c.height * scale).toFloat())
                drawRect(inner, corner, area)
                drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .30f), Color.Transparent), corner.y, corner.y + area.height * .35f), corner, area)
            }
            faces.forEachIndexed { i, (cell, slot) ->
                val c = s.shape.space(cell)
                val corner = Offset(x(c.left + slot.from), y(c.bottom + slot.height)); val area = Size(((slot.to - slot.from) * scale).toFloat(), (slot.height * scale).toFloat())
                val image = images[i]
                if (image != null) drawImage(image, IntOffset.Zero, IntSize(image.width, image.height), IntOffset(corner.x.roundToInt(), corner.y.roundToInt()), IntSize(area.width.roundToInt().coerceAtLeast(1), area.height.roundToInt().coerceAtLeast(1)), filterQuality = FilterQuality.Medium)
                else {
                    drawRect(tones[i], corner, area)
                    drawRect(Color.Black.copy(alpha = .28f), corner, Size(minOf(1f, area.width * .3f), area.height))
                }
            }
        }
        return art
    }

    private fun paint(book: BookEntity, kind: Kind, photo: ImageBitmap?): ImageBitmap {
        val art = ImageBitmap(wide(kind), tall(kind))
        val size = Size(art.width.toFloat(), art.height.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(art), size) {
            when {
                kind == Kind.SPINE -> spine(book, tone(book), photo)
                photo != null -> photo(photo)
                else -> typed(book, tone(book), small = kind == Kind.SMALL)
            }
        }
        return art
    }

    private fun DrawScope.photo(photo: ImageBitmap) {
        val scale = maxOf(size.width / photo.width, size.height / photo.height)
        val w = (size.width / scale).roundToInt().coerceIn(1, photo.width); val h = (size.height / scale).roundToInt().coerceIn(1, photo.height)
        drawImage(photo, IntOffset((photo.width - w) / 2, (photo.height - h) / 2), IntSize(w, h), IntOffset.Zero, IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
        hinge()
    }

    private fun DrawScope.hinge() {
        drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .22f), Color.Transparent), endX = size.width * .09f), size = Size(size.width * .09f, size.height))
        drawRect(Color.White.copy(alpha = .20f), Offset(size.width * .085f, 0f), Size(size.width * .012f, size.height))
    }

    private fun DrawScope.typed(book: BookEntity, tone: Color, small: Boolean) {
        drawRect(Brush.verticalGradient(listOf(lerp(tone, Color.White, .14f), tone, lerp(tone, Color.Black, .3f))))
        val left = (size.width * .16f).roundToInt(); val room = (size.width * .74f).roundToInt()
        fun write(text: String, share: Float, weight: FontWeight, lines: Int, alpha: Float) = measurer.measure(
            text, TextStyle(color = Color.White.copy(alpha = alpha), fontSize = (size.height * share).sp, lineHeight = (size.height * share * 1.15f).sp, fontFamily = FontFamily.Serif, fontWeight = weight),
            overflow = TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = room), density = Density(1f)
        )
        // Palavra comprida diminui a letra, para não ser cortada no meio.
        val longest = book.title.split(' ').maxByOrNull { it.length }.orEmpty()
        val wide = measurer.measure(longest, TextStyle(fontSize = (size.height * .088f).sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold), softWrap = false, maxLines = 1, density = Density(1f)).size.width
        val title = write(book.title, .088f * (room * .98f / wide.coerceAtLeast(1)).coerceIn(.45f, 1f), FontWeight.Bold, 5, 1f)
        drawText(title, topLeft = Offset(left.toFloat(), size.height * .12f))
        // Na miniatura, o nome do autor seria só um borrão.
        if (!small && !book.lacksAuthor) write(book.author, .052f, FontWeight.Normal, 2, .85f).let { drawText(it, topLeft = Offset(left.toFloat(), size.height * .92f - it.size.height)) }
        hinge()
    }

    /** A lombada: um pedaço da capa em cima, quando há foto, e o título em pé. */
    private fun DrawScope.spine(book: BookEntity, tone: Color, photo: ImageBitmap?) {
        drawRect(Brush.horizontalGradient(listOf(lerp(tone, Color.Black, .25f), lerp(tone, Color.White, .10f), lerp(tone, Color.Black, .22f))))
        val strip = if (photo == null) 0f else .30f
        if (photo != null) {
            val scale = maxOf(size.width / photo.width * 1.7f, size.height * strip / photo.height)
            val w = (size.width / scale).roundToInt().coerceIn(1, photo.width); val h = (size.height * strip / scale).roundToInt().coerceIn(1, photo.height)
            drawImage(photo, IntOffset((photo.width - w) / 2, ((photo.height - h) * .45f).roundToInt()), IntSize(w, h), IntOffset.Zero, IntSize(size.width.roundToInt(), (size.height * strip).roundToInt()), filterQuality = FilterQuality.Medium)
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, tone), size.height * strip * .6f, size.height * strip), size = Size(size.width, size.height * strip + 1f))
            drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .28f), Color.Transparent, Color.Black.copy(alpha = .22f))), size = Size(size.width, size.height * strip))
        }
        val ink = if (tone.luminance() > .45f) Color(0xFF1E1B16) else Color.White
        (if (photo == null) listOf(.035f, .955f) else listOf(.955f)).forEach { drawRect(ink.copy(alpha = .5f), Offset(0f, size.height * it), Size(size.width, size.height * .008f)) }
        val text = measurer.measure(
            book.title, TextStyle(color = ink, fontSize = (size.width * .52f).sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
            overflow = TextOverflow.Ellipsis, maxLines = 1, softWrap = false, constraints = Constraints(maxWidth = (size.height * (.86f - strip)).roundToInt()), density = Density(1f)
        )
        // De baixo para cima, como nas lombadas brasileiras.
        rotate(-90f, Offset.Zero) { drawText(text, topLeft = Offset(-size.height * .93f, (size.width - text.size.height) / 2)) }
    }

    private fun ImageBitmap.meanColor(): Color? = runCatching {
        val step = 6; var r = 0f; var g = 0f; var b = 0f
        for (i in 0 until step) {
            val row = toPixelMap(startX = 0, startY = (height - 1) * i / step, width = width, height = 1)
            for (j in 0 until step) row[(width - 1) * j / step, 0].let { r += it.red; g += it.green; b += it.blue }
        }
        Color(r / 36, g / 36, b / 36)
    }.getOrNull()
}

/** Altura, em pixels, da estante desenhada numa figura só. */
internal const val FRONT_HEIGHT = 380.0
