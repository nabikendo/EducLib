package com.example.popup

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.map.ShelfCell
import com.example.map.ShelfContents
import com.example.room.COVER_RATIO
import com.example.room.CoverArt
import com.example.room.drawPicture
import kotlin.math.abs
import kotlin.math.min

/** Tinta e papel do livro. É um objeto de papel: continua claro também no modo escuro. */
private val Ink = Color(0xFF2B3A8C)
private val Sticker = Color(0xFFFFFFFF)
private val Folded = Color(0xFFD9D8D6)
private val Walls = listOf(Color(0xFFE9E3F0), Color(0xFFE0EBE2), Color(0xFFF3ECD2), Color(0xFFDDE7F2), Color(0xFFF5E4DA))
private val Floors = listOf(Color(0xFFE9D3AE), Color(0xFFDCE9EA), Color(0xFFE6CDA6), Color(0xFFE9D8BE), Color(0xFFDFE3D2))
private val Wood = Color(0xFFE3BE86)
private val WoodSide = Color(0xFFC99F66)
private val WoodInside = Color(0xFFB98F5C)
private val Spines = listOf(
    Color(0xFFE58E7B), Color(0xFF8FB8DE), Color(0xFFF0C96A), Color(0xFF9CC9A4), Color(0xFFC3A6DB),
    Color(0xFFF2B3C0), Color(0xFF7FB6B2), Color(0xFFD9A273)
)
internal val Found = Color(0xFFD8402B)

/** Uma página: a estante e o que há nela. */
class ShelfPage(val shelf: ShelfEntity, val contents: ShelfContents) {
    val levels = shelf.levelCount.coerceIn(1, 12)
    val columns = shelf.columnCount.coerceIn(1, 8)
}

/** Posição do móvel no cômodo: encostado na parede direita, com a frente virada para quem olha. */
private const val CASE_DEPTH = 0.20f
private const val CASE_FROM = 0.07f
private const val CASE_TO = 0.95f
private const val CASE_TOP = 0.94f
private const val BASE = 0.06f

/** Leva um ponto do livro para a tela, centrado na área disponível. */
internal class Stage(size: Size) {
    val unit = min(size.width / 2.3f, size.height / 2.16f)
    private val cx = size.width / 2
    private val cy = size.height * 0.5f + unit * 0.165f
    fun of(p: V3) = Offset(cx + screenX(p) * unit, cy + screenY(p) * unit)
}

/** Os quatro cantos de uma célula na tela. Desenho e toque usam a mesma conta. */
internal fun cellCorners(stage: Stage, spread: Spread, page: ShelfPage, cell: ShelfCell): List<Offset> {
    val b0 = CASE_FROM + 0.02f
    val bw = (CASE_TO - 0.02f - b0) / page.columns
    val yh = (CASE_TOP - 0.025f - BASE) / page.levels
    val bA = b0 + (cell.column - 1) * bw
    val y = BASE + (cell.level - 1) * yh
    val g = min(0.008f, bw * 0.08f)
    return listOf(
        stage.of(spread.at(CASE_DEPTH, bA + g, y + 0.012f)), stage.of(spread.at(CASE_DEPTH, bA + bw - g, y + 0.012f)),
        stage.of(spread.at(CASE_DEPTH, bA + bw - g, y + yh - 0.008f)), stage.of(spread.at(CASE_DEPTH, bA + g, y + yh - 0.008f))
    )
}

internal fun cellAt(stage: Stage, spread: Spread, page: ShelfPage, tap: Offset): ShelfCell? {
    for (level in 1..page.levels) for (column in 1..page.columns) {
        val cell = ShelfCell(level, column)
        if (inside(tap.x, tap.y, cellCorners(stage, spread, page, cell).map { it.x to it.y })) return cell
    }
    return null
}

internal fun DrawScope.drawPopUpBook(pages: List<ShelfPage>, page: Float, foundId: Int?, glow: Float, art: CoverArt? = null) {
    val stage = Stage(size)
    // Sombra do livro na mesa.
    val ground = stage.of(V3(0.05f, 0f, 0.35f))
    scale(1f, 0.36f, ground) {
        drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.26f), Color.Transparent), ground, stage.unit * 1.35f), stage.unit * 1.35f, ground)
    }
    val spreads = spreadsToPaint(pages.size, page)
    spreads.forEach { RoomPainter(this, stage, it, pages[it.index], foundId, glow, art).paint() }
}

private class RoomPainter(
    private val scope: DrawScope,
    private val stage: Stage,
    private val s: Spread,
    private val page: ShelfPage,
    private val foundId: Int?,
    private val glow: Float,
    private val art: CoverArt?
) {
    private val open = s.openness
    private val pop = ((s.openness - 0.4f) / 0.6f).coerceIn(0f, 1f)
    private val line = stage.unit * 0.0062f
    private val tone = s.index % Walls.size

    private fun paper(color: Color) = lerp(lerp(Folded, color, 0.35f), color, open)
    private fun poly(points: List<V3>) = path(points.map(stage::of))
    private fun path(o: List<Offset>) = Path().apply { moveTo(o[0].x, o[0].y); o.drop(1).forEach { lineTo(it.x, it.y) }; close() }
    private fun Path.fill(color: Color, alpha: Float = 1f) = apply { scope.drawPath(this, color, alpha) }
    private fun Path.ink(width: Float = 1f, alpha: Float = 1f, color: Color = Ink) =
        apply { scope.drawPath(this, color, alpha, Stroke(line * width, cap = StrokeCap.Round, join = StrokeJoin.Round)) }

    /** Traço à mão: a linha treme de leve, sempre do mesmo jeito. */
    private fun stroke(a: V3, b: V3, width: Float = 1f, alpha: Float = 1f, color: Color = Ink) {
        val p = stage.of(a); val q = stage.of(b)
        val shake = stage.unit * 0.0045f
        val seed = abs((a.x * 991 + a.y * 577 + b.x * 313 + b.z * 131).toInt())
        val m1 = Offset(p.x + (q.x - p.x) * 0.33f, p.y + (q.y - p.y) * 0.33f + (seed % 3 - 1) * shake)
        val m2 = Offset(p.x + (q.x - p.x) * 0.70f, p.y + (q.y - p.y) * 0.70f - (seed / 3 % 3 - 1) * shake)
        scope.drawPath(
            Path().apply { moveTo(p.x, p.y); cubicTo(m1.x, m1.y, m2.x, m2.y, q.x, q.y) },
            color, alpha, Stroke(line * width, cap = StrokeCap.Round)
        )
    }

    private fun leftWall(b: Float, y: Float) = s.at(b, 0f, y)
    private fun rightWall(b: Float, y: Float) = s.at(0f, b, y)

    fun paint() {
        // A parede mais virada para trás primeiro, depois o piso, que passa na frente dela.
        if (abs(s.leftAngle) > abs(s.rightAngle)) { left(); right() } else { right(); left() }
        floor()
        if (open > 0f) window()
        // Os móveis só se armam no fim da abertura: antes disso, o piso ainda está levantado no caminho deles.
        if (pop > 0f) { shelfCase(); extras() }
    }

    private fun wall(point: (Float, Float) -> V3, shade: Float) {
        val corners = listOf(point(0f, 0f), point(1f, 0f), point(1f, WALL), point(0f, WALL))
        poly(corners).fill(lerp(paper(Walls[tone]), Color.Black, shade))
        // Papel dobrado mostra a hachura do verso.
        if (open < 1f) for (i in 1..16) {
            val t = i / 17f
            stroke(point(t, 0f), point((t + 0.12f).coerceAtMost(1f), WALL), 0.35f, 0.22f * (1 - open))
        }
        stroke(corners[0], corners[1]); stroke(corners[1], corners[2]); stroke(corners[2], corners[3]); stroke(corners[3], corners[0])
    }
    private fun left() = wall(::leftWall, 0f)
    private fun right() = wall(::rightWall, 0.035f)

    private fun floor() {
        val o = V3(0f, 0f, 0f)
        val color = paper(Floors[tone])
        // Cada metade do piso recebe luz diferente enquanto dobra: é o que faz o vinco aparecer.
        val fold = (1 - open) * 0.10f
        poly(listOf(o, s.left, s.corner)).fill(color)
        poly(listOf(o, s.right, s.corner)).fill(lerp(color, Color.Black, 0.03f + fold))
        for (i in 1..6) {
            val t = i / 7f
            stroke(mix(s.left, s.corner, t), mix(o, s.corner, t), 0.35f, 0.30f)
            stroke(mix(s.right, s.corner, t), mix(o, s.corner, t), 0.35f, 0.30f)
        }
        if (open > 0f) rug()
        stroke(o, s.corner, 0.9f); stroke(s.left, s.corner); stroke(s.right, s.corner)
    }

    private fun mix(a: V3, b: V3, t: Float) = a * (1 - t) + b * t

    private fun rug() {
        fun half(vararg p: Pair<Float, Float>) = poly(p.map { s.onFloor(it.first, it.second) })
        listOf(
            half(0.50f to 0.44f, 0.92f to 0.44f, 0.92f to 0.90f, 0.90f to 0.90f, 0.50f to 0.50f),
            half(0.50f to 0.50f, 0.90f to 0.90f, 0.50f to 0.90f)
        ).forEach { it.fill(Color(0xFFF1BDB2), open) }
        half(0.50f to 0.44f, 0.92f to 0.44f, 0.92f to 0.90f, 0.90f to 0.90f, 0.50f to 0.90f, 0.50f to 0.50f).ink(0.7f, open)
        half(0.54f to 0.48f, 0.88f to 0.48f, 0.88f to 0.86f, 0.86f to 0.86f, 0.54f to 0.86f, 0.54f to 0.54f).ink(0.4f, 0.6f * open)
    }

    /** Janela com cortinas na parede esquerda, saltando um pouco do papel. */
    private fun window() {
        val lift = 0.03f * open
        fun p(a: Float, y: Float) = s.at(a, lift, y)
        val frame = poly(listOf(p(0.34f, 0.50f), p(0.80f, 0.50f), p(0.80f, 0.92f), p(0.34f, 0.92f)))
        frame.ink(5f, open, Sticker); frame.fill(Color(0xFFCFE4EE), open)
        poly(listOf(p(0.34f, 0.50f), p(0.80f, 0.50f), p(0.80f, 0.60f), p(0.66f, 0.68f), p(0.52f, 0.60f), p(0.34f, 0.66f))).fill(Color(0xFFB9D8B5), open)
        frame.ink(0.9f, open)
        stroke(p(0.57f, 0.50f), p(0.57f, 0.92f), 0.8f, open); stroke(p(0.34f, 0.72f), p(0.80f, 0.72f), 0.8f, open)
        for ((from, to) in listOf(0.29f to 0.39f, 0.75f to 0.86f)) {
            val c = poly(listOf(p(from, 0.44f), p(to, 0.44f), p(to - 0.015f, 0.98f), p(from + 0.01f, 0.98f)))
            c.ink(4f, open, Sticker); c.fill(Color(0xFFF0B8C4), open); c.ink(0.8f, open)
            for (i in 1..2) stroke(p(from + (to - from) * i / 3f, 0.46f), p(from + (to - from) * i / 3f, 0.96f), 0.4f, 0.6f * open)
        }
        stroke(p(0.25f, 0.985f), p(0.90f, 0.985f), 1.6f, open)
    }

    private fun shelfCase() {
        val f = CASE_DEPTH
        fun front(b: Float, y: Float) = s.at(f, b, y)
        val silhouette = poly(listOf(front(CASE_FROM, 0f), front(CASE_TO, 0f), s.at(0f, CASE_TO, 0f), s.at(0f, CASE_TO, CASE_TOP), s.at(0f, CASE_FROM, CASE_TOP), front(CASE_FROM, CASE_TOP)))
        silhouette.ink(6f, pop, Sticker)
        poly(listOf(front(CASE_FROM, CASE_TOP), front(CASE_TO, CASE_TOP), s.at(0f, CASE_TO, CASE_TOP), s.at(0f, CASE_FROM, CASE_TOP))).fill(lerp(Wood, Color.White, 0.25f), pop).ink(0.9f, pop)
        poly(listOf(front(CASE_TO, 0f), s.at(0f, CASE_TO, 0f), s.at(0f, CASE_TO, CASE_TOP), front(CASE_TO, CASE_TOP))).fill(WoodSide, pop).ink(0.9f, pop)
        poly(listOf(front(CASE_FROM, 0f), front(CASE_TO, 0f), front(CASE_TO, CASE_TOP), front(CASE_FROM, CASE_TOP))).fill(Wood, pop).ink(1f, pop)
        var target: Pair<ShelfCell, BookEntity>? = null
        for (level in 1..page.levels) for (column in 1..page.columns) {
            val cell = ShelfCell(level, column)
            val books = page.contents.byCell[cell].orEmpty()
            val hit = books.firstOrNull { it.id == foundId }
            if (hit != null) target = cell to hit
            drawCell(cell, books, hit)
        }
        target?.let { (cell, book) -> pullOut(cell, book) }
    }

    private fun drawCell(cell: ShelfCell, books: List<BookEntity>, hit: BookEntity?) {
        val c = cellCorners(stage, s, page, cell)
        val shape = path(c)
        shape.fill(if (hit != null) lerp(WoodInside, Color(0xFFFFE08A), 0.55f + 0.45f * glow) else WoodInside, pop)
        // Com um livro procurado, o resto da estante recua.
        val strength = (if (foundId != null && hit == null) 0.38f else 1f) * pop
        spines(c, books).forEach { (book, quad) -> if (book.id != foundId) face(book, quad, strength) }
        shape.ink(if (hit != null) 1.6f else 0.6f, pop, if (hit != null) Found else Ink)
    }

    /** A capa do livro, quando cabe de frente; senão, só a lombada na cor dele. */
    private fun face(book: BookEntity, quad: List<Offset>, alpha: Float) {
        val color = art?.tone(book) ?: Spines[abs(book.title.hashCode()) % Spines.size]
        val shape = path(quad)
        val image = if (art != null && (quad[1] - quad[0]).getDistance() > (quad[3] - quad[0]).getDistance() * 0.4f) art.get(book, CoverArt.Kind.SMALL) else null
        if (image == null) shape.fill(color, alpha) else scope.drawPicture(image, floatArrayOf(quad[3].x, quad[3].y, quad[2].x, quad[2].y, quad[1].x, quad[1].y, quad[0].x, quad[0].y), alpha)
        shape.ink(0.55f, alpha)
    }

    /** Lombadas lado a lado, com largura e altura próprias de cada livro. Se não couber tudo, mostra o que cabe. */
    private fun spines(c: List<Offset>, books: List<BookEntity>): List<Pair<BookEntity, List<Offset>>> {
        if (books.isEmpty()) return emptyList()
        // O procurado sempre aparece, mesmo numa prateleira cheia.
        val shown = books.sortedByDescending { it.id == foundId }.take(14).sortedBy { it.title.lowercase() }
        val width = min(0.17f, 0.96f / shown.size)
        fun at(u: Float, v: Float): Offset {
            val low = c[0] + (c[1] - c[0]) * u
            val high = c[3] + (c[2] - c[3]) * u
            return low + (high - low) * v
        }
        // Poucos livros: as capas ficam de frente.
        val cover = 0.78f * COVER_RATIO.toFloat() * (c[3] - c[0]).getDistance() / (c[1] - c[0]).getDistance().coerceAtLeast(1f)
        if (art != null && shown.size * (cover + 0.02f) <= 0.96f) return shown.mapIndexed { i, book ->
            val from = 0.02f + i * (cover + 0.02f)
            book to listOf(at(from, 0f), at(from + cover, 0f), at(from + cover, 0.78f), at(from, 0.78f))
        }
        var x = 0.02f
        return shown.map { book ->
            val h = abs(book.title.hashCode())
            val w = width * (0.72f + (h % 7) * 0.04f)
            val top = 0.66f + (h / 7 % 6) * 0.045f
            val quad = listOf(at(x, 0f), at(x + w, 0f), at(x + w, top), at(x, top))
            x += w + width * 0.04f
            book to quad
        }
    }

    /** O livro achado sai da prateleira, com contorno branco de adesivo. */
    private fun pullOut(cell: ShelfCell, book: BookEntity) {
        val quad = spines(cellCorners(stage, s, page, cell), page.contents.byCell[cell].orEmpty()).firstOrNull { it.first.id == book.id }?.second ?: return
        val out = stage.of(s.at(0.10f + 0.03f * glow, 0f, 0.012f)) - stage.of(V3(0f, 0f, 0f))
        val center = quad.fold(Offset.Zero) { a, o -> a + o } / 4f
        val moved = quad.map { center + (it - center) * 1.45f + out }
        path(moved).ink(6f, pop, Sticker)
        // A capa: a espessura que aparece quando o livro sai.
        path(listOf(quad[1], moved[1], moved[2], quad[2])).fill(lerp(Found, Color.White, 0.35f), pop).ink(0.7f, pop)
        path(moved).fill(Found, pop).ink(1f, pop)
        if (art != null) { face(book, moved, pop); path(moved).ink(1.6f, pop, Found); return }
        val band = listOf(0.70f, 0.80f).map { v -> (moved[0] + (moved[3] - moved[0]) * v) to (moved[1] + (moved[2] - moved[1]) * v) }
        band.forEach { (a, b) -> scope.drawLine(Color.White.copy(alpha = 0.85f * pop), a, b, line * 0.9f) }
    }

    private fun box(a0: Float, a1: Float, b0: Float, b1: Float, y0: Float, y1: Float, color: Color) {
        val outline = poly(listOf(s.at(a1, b0, y0), s.at(a1, b1, y0), s.at(a0, b1, y0), s.at(a0, b1, y1), s.at(a0, b0, y1), s.at(a1, b0, y1)))
        outline.ink(4.5f, pop, Sticker)
        poly(listOf(s.at(a0, b0, y1), s.at(a1, b0, y1), s.at(a1, b1, y1), s.at(a0, b1, y1))).fill(lerp(color, Color.White, 0.3f), pop).ink(0.8f, pop)
        poly(listOf(s.at(a1, b0, y0), s.at(a1, b1, y0), s.at(a1, b1, y1), s.at(a1, b0, y1))).fill(color, pop).ink(0.8f, pop)
        poly(listOf(s.at(a0, b1, y0), s.at(a1, b1, y0), s.at(a1, b1, y1), s.at(a0, b1, y1))).fill(lerp(color, Color.Black, 0.12f), pop).ink(0.8f, pop)
    }

    /** Um banquinho e uma pilha de livros: dão escala e deixam o canto habitado, sem tapar a estante. */
    private fun extras() {
        val y = s.onFloor(0.73f, 0.21f).y
        box(0.60f, 0.86f, 0.10f, 0.32f, y, y + 0.05f, Color(0xFF9CC9A4))
        box(0.62f, 0.85f, 0.12f, 0.31f, y + 0.05f, y + 0.09f, Color(0xFFF0C96A))
        box(0.61f, 0.83f, 0.11f, 0.30f, y + 0.09f, y + 0.135f, Color(0xFF8FB8DE))
    }
}
