package com.example.room

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.map.ShelfCell
import com.example.map.Vec3
import com.example.tools.Furniture
import com.example.tools.FurnitureKind
import com.example.tools.ShelfColor
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibrarySurface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Uma estante pronta para desenhar, com os livros já arrumados nos vãos. */
class RoomShelf(val shelf: ShelfEntity, val foot: Footprint, val color: ShelfColor, val slots: Map<ShelfCell, List<BookSlot>>, val bookCount: Int) {
    val shape = CaseShape(foot, shelf.levelCount.coerceIn(1, ShelfEntity.MAX_LEVELS), shelf.columnCount.coerceIn(1, ShelfEntity.MAX_COLUMNS))
}

/** O que muda no desenho conforme o que a pessoa está fazendo. */
class RoomMarks(
    /** A estante da frente. O que estiver entre ela e quem olha não é desenhado. */
    val front: RoomShelf? = null,
    val selected: String? = null,
    val foundBook: Int? = null,
    /** Livro na mão de quem arrasta: o lugar dele fica vazio. */
    val held: Int? = null,
    val target: Pair<Int, ShelfCell>? = null,
    val names: Boolean = true,
    val dark: Boolean = false,
    /** O livro que a pessoa está olhando na fileira de baixo. */
    val lookingAt: Int? = null
)

private val Found = Color(0xFFE0703A)
private val Paper = Color(0xFFF3EDDF)
private val TableTop = Color(0xFFD9B383)
private val TableLeg = Color(0xFF7A6350)
private val ChairSeat = Color(0xFF4F86B8)

internal class RoomPainter(
    private val scope: DrawScope, private val view: RoomView, private val art: CoverArt, private val measurer: TextMeasurer, private val marks: RoomMarks
) {
    private val eye = view.eye
    private val line = scope.density

    /** Onde cada nome ficou na tela, para o toque no nome valer como toque na estante. */
    val plates = LinkedHashMap<String, Rect>()

    fun paint(bounds: RoomBounds, shelves: List<RoomShelf>, furniture: List<Furniture>) {
        room(bounds)
        val byKey = shelves.associateBy { it.foot.key }; val pieces = furniture.associateBy { it.uid }
        val all = (shelves.map { it.foot } + furniture.map { it.footprint() }).filter { it.key == marks.front?.foot?.key || !blocksFront(it) }
        all.forEach { shadow(it, round = pieces[it.key]?.kind == FurnitureKind.ROUND_TABLE) }
        for (foot in paintOrder(all, eye)) {
            byKey[foot.key]?.let(::shelf) ?: pieces[foot.key]?.let { piece(it, foot) }
        }
        if (marks.names) shelves.sortedBy { if (it.foot.key == marks.selected) 0.0 else view.depth(it.foot.local(0.0, it.foot.height, 0.0)) }.forEach(::name)
        shelves.firstOrNull { s -> marks.foundBook != null && s.slots.values.any { list -> list.any { it.book.id == marks.foundBook } } }?.let { if (it !== marks.front) pin(it) }
    }

    private fun blocksFront(foot: Footprint): Boolean {
        val front = marks.front?.foot ?: return false
        return front.inside(Vec3(foot.x, 0.0, foot.z)).z > front.depth / 2
    }

    // ---------------------------------------------------------------- Traço

    private fun path(points: List<Vec3>): Path? = view.polygon(points)?.let { p ->
        Path().apply { moveTo(p[0], p[1]); for (i in 1 until p.size / 2) lineTo(p[i * 2], p[i * 2 + 1]); close() }
    }
    private fun fill(color: Color, vararg points: Vec3) { path(points.asList())?.let { scope.drawPath(it, color) } }
    private fun outline(color: Color, width: Float, points: List<Vec3>) { path(points)?.let { scope.drawPath(it, color, style = Stroke(width * line, join = StrokeJoin.Round)) } }

    /** Uma figura colada em quatro cantos: alto-esquerdo, alto-direito, baixo-direito e baixo-esquerdo. */
    private fun picture(image: ImageBitmap?, fallback: Color, a: Vec3, b: Vec3, c: Vec3, d: Vec3) {
        val quad = view.polygon(listOf(a, b, c, d)) ?: return
        if (image == null || quad.size != 8 || !scope.drawPicture(image, quad)) fill(fallback, a, b, c, d)
    }

    // ---------------------------------------------------------------- Sala

    private fun room(b: RoomBounds) {
        val wall = if (marks.dark) Color(0xFF45413A) else Color(0xFFF2EDE3)
        val floor = if (marks.dark) Color(0xFF55493B) else Color(0xFFE2CDAA)
        path(b.floor)?.let { scope.drawPath(it, floor) }
        // Tábuas do piso, uma mais clara e uma mais escura.
        val planks = ((b.maxZ - b.minZ) / 0.4).toInt()
        if (planks < 200) for (i in 0..planks step 2) {
            val z0 = b.minZ + i * 0.4; val z1 = minOf(z0 + 0.4, b.maxZ)
            fill(lerp(floor, Color.Black, .045f), Vec3(b.minX, 0.0, z1), Vec3(b.maxX, 0.0, z1), Vec3(b.maxX, 0.0, z0), Vec3(b.minX, 0.0, z0))
        }
        // Só as paredes do fundo: as da frente tapariam a sala.
        if (eye.x > b.minX) wall(b, wall, .07f, Vec3(b.minX, 0.0, b.maxZ), Vec3(b.minX, 0.0, b.minZ))
        if (eye.x < b.maxX) wall(b, wall, .05f, Vec3(b.maxX, 0.0, b.minZ), Vec3(b.maxX, 0.0, b.maxZ))
        if (eye.z > b.minZ) wall(b, wall, 0f, Vec3(b.minX, 0.0, b.minZ), Vec3(b.maxX, 0.0, b.minZ))
        if (eye.z < b.maxZ) wall(b, wall, .02f, Vec3(b.maxX, 0.0, b.maxZ), Vec3(b.minX, 0.0, b.maxZ))
    }

    private fun wall(b: RoomBounds, color: Color, shade: Float, from: Vec3, to: Vec3) {
        fun up(p: Vec3, y: Double) = p.copy(y = y)
        fill(lerp(color, Color.Black, shade), from, to, up(to, b.height), up(from, b.height))
        fill(lerp(color, Color.Black, shade + .16f), from, to, up(to, .1), up(from, .1))
        // Janelas altas, espaçadas pela parede.
        val run = to - from; val count = (run.length() / 3.2).toInt().coerceIn(0, 12)
        for (i in 1..count) {
            val mid = i / (count + 1.0); val half = 0.55 / run.length()
            fun at(t: Double, y: Double) = up(from + run * t, y)
            fun pane(grow: Double, tint: Color) = fill(tint, at(mid - half - grow / run.length(), 1.5 - grow), at(mid + half + grow / run.length(), 1.5 - grow), at(mid + half + grow / run.length(), 2.3 + grow), at(mid - half - grow / run.length(), 2.3 + grow))
            pane(.05, lerp(color, Color.White, if (marks.dark) .25f else .8f))
            pane(0.0, if (marks.dark) Color(0xFF2B3A4A) else Color(0xFFCDE4F0))
        }
    }

    private fun shadow(foot: Footprint, round: Boolean) {
        listOf(.10 to .05f, .05 to .08f).forEach { (grow, alpha) ->
            path(if (round) rim(foot.width / 2 + grow).map { (x, z) -> foot.local(x, 0.0, z) } else foot.corners(grow))?.let { scope.drawPath(it, Color.Black.copy(alpha = alpha)) }
        }
        if (foot.key == marks.selected) {
            path(foot.corners(.12))?.let { scope.drawPath(it, LibraryForest.copy(alpha = .28f)) }
            outline(LibraryForest, 2.5f, foot.corners(.12))
        }
    }

    private fun rim(radius: Double) = List(24) { i -> (2 * PI * i / 24).let { cos(it) * radius to sin(it) * radius } }

    // ---------------------------------------------------------------- Peças

    /** As faces visíveis de uma caixa, em medidas da própria peça. */
    private fun box(foot: Footprint, x0: Double, x1: Double, y0: Double, y1: Double, z0: Double, z1: Double, color: Color, front: Boolean = true) {
        val e = foot.inside(eye)
        fun p(x: Double, y: Double, z: Double) = foot.local(x, y, z)
        if (e.z < z0) fill(lerp(color, Color.Black, .20f), p(x0, y0, z0), p(x1, y0, z0), p(x1, y1, z0), p(x0, y1, z0))
        if (front && e.z > z1) fill(color, p(x0, y0, z1), p(x1, y0, z1), p(x1, y1, z1), p(x0, y1, z1))
        if (e.x < x0) fill(lerp(color, Color.Black, .14f), p(x0, y0, z0), p(x0, y0, z1), p(x0, y1, z1), p(x0, y1, z0))
        if (e.x > x1) fill(lerp(color, Color.Black, .14f), p(x1, y0, z0), p(x1, y0, z1), p(x1, y1, z1), p(x1, y1, z0))
        if (e.y > y1) fill(lerp(color, Color.White, .22f), p(x0, y1, z0), p(x1, y1, z0), p(x1, y1, z1), p(x0, y1, z1))
        if (e.y < y0) fill(lerp(color, Color.Black, .30f), p(x0, y0, z0), p(x1, y0, z0), p(x1, y0, z1), p(x0, y0, z1))
    }

    private fun piece(item: Furniture, foot: Footprint) {
        val w = foot.width / 2; val d = foot.depth / 2; val h = foot.height
        val e = foot.inside(eye)
        when (item.kind) {
            FurnitureKind.TABLE -> {
                legs(foot, w - .05, d - .05, .025, h - .04)
                box(foot, -w, w, h - .04, h, -d, d, TableTop)
            }
            FurnitureKind.ROUND_TABLE -> {
                box(foot, -.05, .05, 0.0, h - .04, -.05, .05, TableLeg)
                val rim = rim(w)
                for (i in rim.indices) {
                    val (ax, az) = rim[i]; val (bx, bz) = rim[(i + 1) % rim.size]
                    if ((e.x - ax) * (ax + bx) + (e.z - az) * (az + bz) > 0)
                        fill(lerp(TableTop, Color.Black, .12f), foot.local(ax, h - .04, az), foot.local(bx, h - .04, bz), foot.local(bx, h, bz), foot.local(ax, h, az))
                }
                path(rim.map { (x, z) -> foot.local(x, h, z) })?.let { scope.drawPath(it, lerp(TableTop, Color.White, .22f)) }
            }
            FurnitureKind.CHAIR -> {
                val seat = .45
                legs(foot, w - .03, d - .03, .018, seat - .03)
                val back = { box(foot, -w, w, seat, h, -d, -d + .035, ChairSeat) }
                if (e.z > -d) back()
                box(foot, -w, w, seat - .03, seat, -d, d, ChairSeat)
                if (e.z <= -d) back()
            }
        }
    }

    private fun legs(foot: Footprint, x: Double, z: Double, half: Double, top: Double) {
        listOf(-x to -z, x to -z, -x to z, x to z).sortedByDescending { (lx, lz) -> (foot.local(lx, 0.0, lz) - eye).length() }
            .forEach { (lx, lz) -> box(foot, lx - half, lx + half, 0.0, top, lz - half, lz + half, TableLeg) }
    }

    // ---------------------------------------------------------------- Estante

    private fun shelf(s: RoomShelf) {
        val foot = s.foot; val shape = s.shape; val e = foot.inside(eye)
        val w = foot.width / 2; val d = foot.depth / 2; val h = foot.height
        val color = Color(s.color.argb).let { if (marks.dark) lerp(it, Color.Black, .12f) else it }
        if (e.z <= d) { box(foot, -w, w, 0.0, h, -d, d, color); return }
        val inner = lerp(color, Color.Black, .34f)
        fill(inner, foot.local(-w, 0.0, -d + .012), foot.local(w, 0.0, -d + .012), foot.local(w, h, -d + .012), foot.local(-w, h, -d + .012))
        val scale = view.scaleAt(foot.local(0.0, h / 2, d))
        val flat = if (foot.key != marks.front?.foot?.key && h * scale < FRONT_HEIGHT * 1.1) art.front(s, color, inner) else null
        if (flat != null) picture(flat, color, foot.local(-w, h, d), foot.local(w, h, d), foot.local(w, 0.0, d), foot.local(-w, 0.0, d)) else open(s, e, color, inner, scale)
        box(foot, -w, w, 0.0, h, -d, d, color, front = false)
        if (foot.key == marks.selected) outline(LibraryForest, 2.5f, listOf(foot.local(-w, 0.0, d), foot.local(w, 0.0, d), foot.local(w, h, d), foot.local(-w, h, d)))
        marks.foundBook?.let { id -> s.slots.forEach { (cell, list) -> list.firstOrNull { it.book.id == id }?.let { pulledOut(s, shape.space(cell), it) } } }
    }

    /** A estante com fundo de verdade: cada vão, cada livro. */
    private fun open(s: RoomShelf, e: Vec3, color: Color, inner: Color, scale: Double) {
        val foot = s.foot; val shape = s.shape; val w = foot.width / 2; val d = foot.depth / 2
        // Do vão mais longe para o mais perto: a tábua de um tapa o que vaza do vizinho.
        val cells = (1..shape.levels).flatMap { level -> (1..shape.columns).map { shape.space(ShelfCell(level, it)) } }
            .sortedByDescending { abs((it.left + it.right) / 2 - e.x) + abs((it.bottom + it.top) / 2 - e.y) }
        for (space in cells) cell(s, space, e, color, inner, scale)
        // Rodapé.
        fill(lerp(color, Color.Black, .10f), foot.local(-w, 0.0, d), foot.local(w, 0.0, d), foot.local(w, shape.base, d), foot.local(-w, shape.base, d))
    }

    private fun cell(s: RoomShelf, c: CellSpace, e: Vec3, color: Color, inner: Color, scale: Double) {
        val foot = s.foot; val shape = s.shape; val f = shape.front; val b = -f + .012; val t = shape.board
        fun p(x: Double, y: Double, z: Double) = foot.local(x, y, z)
        if (scale * c.height > 14) {
            if (e.x > c.left) fill(lerp(inner, Color.White, .10f), p(c.left, c.bottom, b), p(c.left, c.bottom, f), p(c.left, c.top, f), p(c.left, c.top, b))
            if (e.x < c.right) fill(lerp(inner, Color.White, .06f), p(c.right, c.bottom, b), p(c.right, c.bottom, f), p(c.right, c.top, f), p(c.right, c.top, b))
            if (e.y > c.bottom) fill(lerp(color, Color.Black, .12f), p(c.left, c.bottom, b), p(c.right, c.bottom, b), p(c.right, c.bottom, f), p(c.left, c.bottom, f))
            if (e.y < c.top) fill(lerp(inner, Color.Black, .18f), p(c.left, c.top, b), p(c.right, c.top, b), p(c.right, c.top, f), p(c.left, c.top, f))
        }
        val target = marks.target?.let { it.first == s.shelf.id && it.second == c.cell } == true
        if (target) fill(LibraryForest.copy(alpha = .55f), p(c.left, c.bottom, b), p(c.right, c.bottom, b), p(c.right, c.top, b), p(c.left, c.top, b))
        s.slots[c.cell].orEmpty().forEach { slot -> if (slot.book.id != marks.held && slot.book.id != marks.foundBook) book(s, c, slot, e, scale) }
        s.slots[c.cell].orEmpty().firstOrNull { it.book.id == marks.lookingAt && it.book.id != marks.foundBook }?.let { slot ->
            val x0 = c.left + slot.from; val x1 = c.left + slot.to; val z = shape.bookFront
            val edge = listOf(p(x0, c.bottom, z), p(x1, c.bottom, z), p(x1, c.bottom + slot.height, z), p(x0, c.bottom + slot.height, z))
            // Branco por fora: o contorno aparece em estante de qualquer cor.
            outline(Color.White, 5f, edge); outline(LibraryForest, 2f, edge)
        }
        // As tábuas em volta do vão, pela frente.
        fill(color, p(c.left - t, c.bottom - t, f), p(c.left, c.bottom - t, f), p(c.left, c.top + t, f), p(c.left - t, c.top + t, f))
        fill(color, p(c.right, c.bottom - t, f), p(c.right + t, c.bottom - t, f), p(c.right + t, c.top + t, f), p(c.right, c.top + t, f))
        fill(lerp(color, Color.White, .10f), p(c.left, c.bottom - t, f), p(c.right, c.bottom - t, f), p(c.right, c.bottom, f), p(c.left, c.bottom, f))
        fill(lerp(color, Color.White, .10f), p(c.left, c.top, f), p(c.right, c.top, f), p(c.right, c.top + t, f), p(c.left, c.top + t, f))
        if (target) outline(LibraryForest, 3f, listOf(p(c.left, c.bottom, f), p(c.right, c.bottom, f), p(c.right, c.top, f), p(c.left, c.top, f)))
    }

    private fun book(s: RoomShelf, c: CellSpace, slot: BookSlot, e: Vec3, scale: Double) {
        val z = s.shape.bookFront; val back = z - minOf(.15, s.foot.depth * .5)
        val x0 = c.left + slot.from; val x1 = c.left + slot.to; val y0 = c.bottom; val y1 = c.bottom + slot.height
        fun p(x: Double, y: Double, z: Double) = s.foot.local(x, y, z)
        val tone = art.tone(slot.book)
        val pixels = slot.height * scale
        if (e.y > y1 && pixels > 20) fill(Paper, p(x0, y1, back), p(x1, y1, back), p(x1, y1, z), p(x0, y1, z))
        if (e.x > x1 && pixels > 20) fill(lerp(tone, Color.Black, .35f), p(x1, y0, z), p(x1, y0, back), p(x1, y1, back), p(x1, y1, z))
        if (e.x < x0 && pixels > 20) fill(lerp(tone, Color.Black, .35f), p(x0, y0, back), p(x0, y0, z), p(x0, y1, z), p(x0, y1, back))
        val image = when {
            pixels < 12 -> null
            slot.facing -> large(slot.book, pixels)
            pixels > 90 -> art.get(slot.book, CoverArt.Kind.SPINE)
            else -> null
        }
        picture(image, if (slot.facing) tone else lerp(tone, Color.Black, .08f), p(x0, y1, z), p(x1, y1, z), p(x1, y0, z), p(x0, y0, z))
        if (!slot.facing && image == null && pixels > 20) outline(Color.Black.copy(alpha = .25f), .5f, listOf(p(x0, y0, z), p(x1, y0, z), p(x1, y1, z), p(x0, y1, z)))
    }

    /** A miniatura serve até a capa passar do tamanho dela; aí vem a grande, com a miniatura no lugar enquanto ela não chega. */
    private fun large(book: BookEntity, pixels: Double): ImageBitmap? =
        (if (pixels > CoverArt.Kind.SMALL.height * 1.2) art.get(book, CoverArt.Kind.LARGE) else null) ?: art.get(book, CoverArt.Kind.SMALL)

    /** O livro procurado sai da prateleira, com um contorno. */
    private fun pulledOut(s: RoomShelf, c: CellSpace, slot: BookSlot) {
        val z = s.shape.front + .05; val mid = c.left + (slot.from + slot.to) / 2; val half = (slot.to - slot.from) / 2 * 1.12
        val y0 = c.bottom + .01; val y1 = y0 + slot.height * 1.12
        fun p(x: Double, y: Double) = s.foot.local(x, y, z)
        val pixels = slot.height * view.scaleAt(p(mid, y0))
        fill(Found, p(mid - half - .012, y0 - .012), p(mid + half + .012, y0 - .012), p(mid + half + .012, y1 + .012), p(mid - half - .012, y1 + .012))
        picture(large(slot.book, pixels), art.tone(slot.book), p(mid - half, y1), p(mid + half, y1), p(mid + half, y0), p(mid - half, y0))
    }

    private fun point(v: Vec3): Offset? = view.polygon(listOf(v, v, v))?.let { Offset(it[0], it[1]) }

    private fun pin(s: RoomShelf) {
        val (cell, slot) = s.slots.entries.firstNotNullOf { (cell, list) -> list.firstOrNull { it.book.id == marks.foundBook }?.let { cell to it } }
        val c = s.shape.space(cell); val x = c.left + (slot.from + slot.to) / 2
        val base = point(s.foot.local(x, c.bottom + slot.height, s.shape.front + .05)) ?: return
        val head = point(s.foot.local(x, s.foot.height + .7, s.shape.front + .05)) ?: return
        scope.drawLine(Found, base, head, strokeWidth = 2.5f * line)
        scope.drawCircle(Color.White, 9f * line, head); scope.drawCircle(Found, 7f * line, head)
    }

    private fun name(s: RoomShelf) {
        val at = point(s.foot.local(0.0, s.foot.height + .10, 0.0)) ?: return
        val picked = s.foot.key == marks.selected
        val label = measurer.measure(
            s.shelf.name, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (picked) Color.White else LibraryInk),
            overflow = TextOverflow.Ellipsis, maxLines = 1, softWrap = false, constraints = androidx.compose.ui.unit.Constraints(maxWidth = (130 * line).toInt())
        )
        val pad = Size(8 * line, 3 * line)
        val box = Size(label.size.width + pad.width * 2, label.size.height + pad.height * 2)
        val corner = Offset(at.x - box.width / 2, at.y - box.height)
        // Com muitas estantes, vale o nome da mais próxima. Os outros aparecem ao chegar perto ou girar.
        val plate = Rect(corner, box)
        if (plates.values.any { it.overlaps(plate) }) return
        plates[s.foot.key] = plate
        scope.drawRoundRect(if (picked) LibraryForest else LibrarySurface.copy(alpha = .92f), corner, box, CornerRadius(box.height / 2))
        scope.drawText(label, topLeft = corner + Offset(pad.width, pad.height))
    }
}

/** Desenha [image] deformada para caber em quatro cantos: alto-esquerdo, alto-direito, baixo-direito e baixo-esquerdo. */
internal fun DrawScope.drawPicture(image: ImageBitmap, quad: FloatArray, alpha: Float = 1f): Boolean {
    val m = rectToQuad(image.width.toDouble(), image.height.toDouble(), quad) ?: return false
    val matrix = Matrix().apply {
        values[Matrix.ScaleX] = m[0].toFloat(); values[Matrix.SkewX] = m[1].toFloat(); values[Matrix.TranslateX] = m[2].toFloat()
        values[Matrix.SkewY] = m[3].toFloat(); values[Matrix.ScaleY] = m[4].toFloat(); values[Matrix.TranslateY] = m[5].toFloat()
        values[Matrix.Perspective0] = m[6].toFloat(); values[Matrix.Perspective1] = m[7].toFloat(); values[Matrix.Perspective2] = m[8].toFloat()
    }
    PicturePaint.alpha = alpha
    drawIntoCanvas { it.save(); it.concat(matrix); it.drawImage(image, Offset.Zero, PicturePaint); it.restore() }
    return true
}
private val PicturePaint = Paint().apply { filterQuality = FilterQuality.Medium; isAntiAlias = true }
