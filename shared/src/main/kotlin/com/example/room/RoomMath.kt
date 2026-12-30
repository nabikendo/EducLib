package com.example.room

import com.example.data.BookEntity
import com.example.map.NEAR_PLANE
import com.example.map.OrbitCamera
import com.example.map.ShelfBox
import com.example.map.ShelfCell
import com.example.map.Vec3
import com.example.tools.Furniture
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/*
 * Geometria da sala virtual. Código puro, testável na JVM, com os mesmos eixos do mapa 3D: Y para cima e a planta em XZ.
 * A frente de uma estante olha para +Z local; a prateleira 1 é a de baixo e a coluna 1, a da esquerda de quem olha de frente.
 */

/** Uma [OrbitCamera] pronta para uma tela: projeta, recorta o que passa por trás de quem olha e faz o caminho de volta. */
class RoomView(val camera: OrbitCamera, val width: Double, val height: Double) {
    private val cosY = cos(Math.toRadians(camera.yawDeg)); private val sinY = sin(Math.toRadians(camera.yawDeg))
    private val cosP = cos(Math.toRadians(camera.pitchDeg)); private val sinP = sin(Math.toRadians(camera.pitchDeg))
    val focal = (height / 2) / tan(Math.toRadians(camera.fovDeg) / 2)
    val eye: Vec3 = camera.position()

    /** x para a direita, y para cima e z = distância à frente. */
    private fun seen(p: Vec3): Vec3 {
        val dx = p.x - camera.target.x; val dy = p.y - camera.target.y; val dz = p.z - camera.target.z
        val side = dx * cosY - dz * sinY
        val back = dx * sinY + dz * cosY
        return Vec3(side, dy * cosP - back * sinP, camera.distance - (dy * sinP + back * cosP))
    }

    fun depth(p: Vec3) = seen(p).z
    /** Tamanho na tela de um metro à altura de [p]. */
    fun scaleAt(p: Vec3) = focal / max(depth(p), NEAR_PLANE)

    /** Os cantos na tela, como x, y, x, y…; null se nada ficar à frente de quem olha. Pode voltar com mais cantos que [points]. */
    fun polygon(points: List<Vec3>): FloatArray? {
        val v = points.map(::seen)
        val kept = if (v.all { it.z >= NEAR }) v else buildList {
            v.forEachIndexed { i, a ->
                val b = v[(i + 1) % v.size]
                if (a.z >= NEAR) add(a)
                if ((a.z >= NEAR) != (b.z >= NEAR)) add(a + (b - a) * ((NEAR - a.z) / (b.z - a.z)))
            }
        }
        if (kept.size < 3) return null
        return FloatArray(kept.size * 2) { i -> kept[i / 2].let { p -> (if (i % 2 == 0) width / 2 + focal * p.x / p.z else height / 2 - focal * p.y / p.z).toFloat() } }
    }

    /** Onde o toque em ([x], [y]) cruza o plano que passa por [on] com a direção [normal]; null se não cruza à frente. */
    fun hit(x: Double, y: Double, on: Vec3, normal: Vec3): Vec3? {
        val side = (x - width / 2) / focal; val up = (height / 2 - y) / focal
        // O raio na câmera é (side, up, -1), com z para trás; aqui ele volta para a sala.
        val rise = up * cosP - sinP; val back = -up * sinP - cosP
        val ray = Vec3(side * cosY + back * sinY, rise, -side * sinY + back * cosY)
        val along = ray dot normal
        if (abs(along) < 1e-9) return null
        val t = ((on - eye) dot normal) / along
        return if (t > NEAR) eye + ray * t else null
    }

    private companion object { const val NEAR = NEAR_PLANE }
}

/** O que ocupa o piso: uma estante ou um móvel. */
data class Footprint(val key: String, val x: Double, val z: Double, val rotationDeg: Double, val width: Double, val depth: Double, val height: Double) {
    private val c = cos(Math.toRadians(rotationDeg)); private val s = sin(Math.toRadians(rotationDeg))
    val axisX get() = Vec3(c, 0.0, -s)
    val axisZ get() = Vec3(s, 0.0, c)
    fun local(lx: Double, y: Double, lz: Double) = Vec3(x + c * lx + s * lz, y, z - s * lx + c * lz)
    /** O ponto visto da própria peça: x para a direita e z para a frente. */
    fun inside(p: Vec3) = Vec3((p.x - x) * c - (p.z - z) * s, p.y, (p.x - x) * s + (p.z - z) * c)
    fun corners(grow: Double = 0.0): List<Vec3> = (width / 2 + grow).let { w -> (depth / 2 + grow).let { d -> listOf(local(-w, 0.0, d), local(w, 0.0, d), local(w, 0.0, -d), local(-w, 0.0, -d)) } }

    /** Lado de fora em que todos os [points] estão (0 direita, 1 esquerda, 2 frente, 3 fundo); -1 se nenhum. */
    internal fun outerSide(points: List<Vec3>, slack: Double = 1e-6): Int {
        val seen = points.map(::inside)
        return when {
            seen.all { it.x >= width / 2 - slack } -> 0
            seen.all { it.x <= -width / 2 + slack } -> 1
            seen.all { it.z >= depth / 2 - slack } -> 2
            seen.all { it.z <= -depth / 2 + slack } -> 3
            else -> -1
        }
    }
    internal fun isOutside(side: Int, p: Vec3) = inside(p).let { when (side) { 0 -> it.x > width / 2; 1 -> it.x < -width / 2; 2 -> it.z > depth / 2; else -> it.z < -depth / 2 } }
}

fun ShelfBox.footprint() = Footprint(shelfKey(shelfId), centerX, centerZ, rotationDeg, width, depth, height)
fun Furniture.footprint() = Footprint(uid, x, z, rotationDeg.toDouble(), kind.width, kind.depth, kind.height)
fun shelfKey(id: Int) = "$SHELF$id"
private const val SHELF = "estante-"

/** true se as duas peças ocupam o mesmo pedaço do piso. Encostar não conta. */
fun overlap(a: Footprint, b: Footprint) = a.outerSide(b.corners(), 0.005) < 0 && b.outerSide(a.corners(), 0.005) < 0

/**
 * Em que ordem pintar, da de trás para a da frente. Duas peças separadas por uma linha no piso se resolvem por ela: a do
 * lado de quem olha vem depois. Só a distância erraria com uma estante comprida ao lado de uma cadeira.
 */
fun paintOrder(items: List<Footprint>, eye: Vec3): List<Footprint> {
    val corners = items.map { it.corners() }
    val far = items.map { val dx = it.x - eye.x; val dz = it.z - eye.z; dx * dx + dz * dz }
    /** true se [i] fica na frente de [j]. */
    fun inFront(i: Int, j: Int): Boolean {
        items[i].outerSide(corners[j]).let { side -> if (side >= 0) return !items[i].isOutside(side, eye) }
        items[j].outerSide(corners[i]).let { side -> if (side >= 0) return items[j].isOutside(side, eye) }
        return if (far[i] != far[j]) far[i] < far[j] else i > j
    }
    val behind = items.indices.map { i -> items.indices.filter { j -> i != j && inFront(i, j) } }
    val out = ArrayList<Footprint>(items.size); val state = IntArray(items.size)
    // Quem está atrás entra antes. Num círculo (peças sobrepostas), quem já começou não volta a ser visitado.
    fun visit(i: Int) {
        if (state[i] != 0) return
        state[i] = 1
        behind[i].sortedByDescending { far[it] }.forEach(::visit)
        out += items[i]
    }
    items.indices.sortedByDescending { far[it] }.forEach(::visit)
    return out
}

/** As paredes da sala: folga em volta do que existe, nunca menor que uma saleta. */
data class RoomBounds(val minX: Double, val maxX: Double, val minZ: Double, val maxZ: Double, val height: Double) {
    val center get() = Vec3((minX + maxX) / 2, 0.0, (minZ + maxZ) / 2)
    val floor get() = listOf(Vec3(minX, 0.0, maxZ), Vec3(maxX, 0.0, maxZ), Vec3(maxX, 0.0, minZ), Vec3(minX, 0.0, minZ))
}

fun roomBounds(items: List<Footprint>): RoomBounds {
    val points = items.flatMap { it.corners() }.ifEmpty { listOf(Vec3.ZERO) }
    fun span(values: List<Double>, least: Double): Pair<Double, Double> {
        // De meio em meio metro: a parede não treme enquanto alguém arrasta uma peça.
        val from = floor((values.min() - MARGIN) * 2) / 2; val to = ceil((values.max() + MARGIN) * 2) / 2
        val extra = ((least - (to - from)) / 2).coerceAtLeast(0.0)
        return from - extra to to + extra
    }
    val x = span(points.map { it.x }, 5.0); val z = span(points.map { it.z }, 4.0)
    return RoomBounds(x.first, x.second, z.first, z.second, max(2.6, (items.maxOfOrNull { it.height } ?: 0.0) + 0.4))
}

private const val MARGIN = 1.0
private const val FOV = 45.0

/** A menor distância em que todos os [points] cabem na tela, olhando para [target]. */
private fun framing(points: List<Vec3>, target: Vec3, yawDeg: Double, pitchDeg: Double, aspect: Double, slack: Double): OrbitCamera {
    val up = tan(Math.toRadians(FOV) / 2) / slack; val side = up * aspect.coerceAtLeast(0.2)
    val yaw = Math.toRadians(yawDeg); val pitch = Math.toRadians(pitchDeg)
    val distance = points.maxOf { p ->
        val d = p - target
        val x = d.x * cos(yaw) - d.z * sin(yaw); val back = d.x * sin(yaw) + d.z * cos(yaw)
        val y = d.y * cos(pitch) - back * sin(pitch); val near = d.y * sin(pitch) + back * cos(pitch)
        near + max(abs(x) / side, abs(y) / up)
    }
    return OrbitCamera(target, yawDeg, pitchDeg, max(distance, 1.0), FOV)
}

/**
 * A sala vista de cima com todas as peças na tela. Olha do lado para o qual a maioria das estantes está virada e, dali, um
 * pouco para a esquerda ou para a direita: o que deixar tudo maior nesta tela.
 */
fun roomCamera(bounds: RoomBounds, items: List<Footprint>, aspect: Double, pitchDeg: Double = 52.0): OrbitCamera {
    val points = items.flatMap { f -> f.corners(.35).flatMap { listOf(it, it.copy(y = f.height + .25)) } }.ifEmpty { bounds.floor }
    val target = Vec3((points.minOf { it.x } + points.maxOf { it.x }) / 2, 0.5, (points.minOf { it.z } + points.maxOf { it.z }) / 2)
    val shelves = items.filter { it.key.startsWith(SHELF) }
    val side = (shelves.groupingBy { Math.round(it.rotationDeg / 15).mod(24L) }.eachCount().maxWithOrNull(compareBy({ it.value }, { -it.key }))?.key ?: 0L) * 15.0
    return listOf(20, -20, 30, -30, 42, -42).map { framing(points, target, side + it, pitchDeg, aspect, 1.04) }.minBy { it.distance }
}

/** De pé na frente da estante, com ela inteira na tela. */
fun shelfCamera(shelf: Footprint, aspect: Double): OrbitCamera {
    val w = shelf.width / 2; val d = shelf.depth / 2
    val front = listOf(shelf.local(-w, 0.0, d), shelf.local(w, 0.0, d), shelf.local(-w, shelf.height, d), shelf.local(w, shelf.height, d))
    return framing(front, shelf.local(0.0, shelf.height / 2, d), shelf.rotationDeg, 6.0, aspect, 1.08)
}

/** Caminho entre duas câmeras, girando pelo lado mais curto. */
fun between(a: OrbitCamera, b: OrbitCamera, t: Double): OrbitCamera {
    val turn = (b.yawDeg - a.yawDeg + 180).mod(360.0) - 180
    fun mix(from: Double, to: Double) = from + (to - from) * t
    return OrbitCamera(a.target + (b.target - a.target) * t, a.yawDeg + turn * t, mix(a.pitchDeg, b.pitchDeg), mix(a.distance, b.distance), mix(a.fovDeg, b.fovDeg))
}

// ------------------------------------------------------------------ Por dentro da estante

/** O vão de uma prateleira, em metros, visto da própria estante. */
data class CellSpace(val cell: ShelfCell, val left: Double, val right: Double, val bottom: Double, val top: Double) {
    val width get() = right - left
    val height get() = top - bottom
}

/** O corpo da estante: rodapé, tábuas e vãos. */
class CaseShape(val foot: Footprint, val levels: Int, val columns: Int) {
    val board = min(0.028, min(foot.width / columns, foot.height / levels) * 0.12)
    val base = min(0.07, foot.height * 0.05)
    private val levelStep = (foot.height - base - board) / levels
    private val columnStep = (foot.width - board) / columns
    val front = foot.depth / 2
    /** Onde fica a capa: um pouco para dentro da tábua. */
    val bookFront = front - min(0.035, foot.depth * 0.15)

    fun space(cell: ShelfCell): CellSpace {
        val left = -foot.width / 2 + board + (cell.column - 1) * columnStep
        val bottom = base + board + (cell.level - 1) * levelStep
        return CellSpace(cell, left, left + columnStep - board, bottom, bottom + levelStep - board)
    }

    /** O vão em que ([lx], [y]) cai, contando a tábua como parte do vão mais perto; null fora da estante. */
    fun cellAt(lx: Double, y: Double): ShelfCell? {
        if (lx < -foot.width / 2 || lx > foot.width / 2 || y < 0 || y > foot.height) return null
        return ShelfCell(((y - base) / levelStep).toInt().coerceIn(0, levels - 1) + 1, ((lx + foot.width / 2) / columnStep).toInt().coerceIn(0, columns - 1) + 1)
    }
}

/** Um livro no vão: de [from] a [to] a partir da esquerda. [facing] = com a capa para a frente; senão, só a lombada. */
data class BookSlot(val book: BookEntity, val from: Double, val to: Double, val height: Double, val facing: Boolean)

const val COVER_RATIO = 0.68

/**
 * Como os livros ficam num vão. Enquanto cabem, todos mostram a capa; quando apertam, os que não cabem viram lombada, como
 * numa estante de verdade. A capa fica com quem é [preferred] (o livro procurado) e depois com quem tem foto.
 */
fun bookSlots(books: List<BookEntity>, width: Double, height: Double, preferred: Int? = null): List<BookSlot> {
    if (books.isEmpty() || width <= 0 || height <= 0) return emptyList()
    val tall = min(height * 0.88, 0.32)
    val cover = min(tall * COVER_RATIO, width * 0.96)
    val gap = cover * 0.06
    val spine = min(0.034, cover * 0.3)
    val count = books.size; val room = width - gap
    val facing = (min(count.toDouble(), (room - count * spine) / (cover + gap - spine))).toInt().coerceIn(if (preferred != null && books.any { it.id == preferred }) 1 else 0, count)
    val shown = books.indices.sortedWith(compareBy({ books[it].id != preferred }, { books[it].photoPath.isNullOrBlank() }, { it })).take(facing).toHashSet()
    val rest = count - facing
    val thin = if (rest == 0) 0.0 else min(spine, (room - facing * (cover + gap)) / rest)
    var x = gap / 2
    return books.mapIndexed { i, book ->
        val face = i in shown
        val wide = if (face) cover else thin
        val tone = abs(book.title.hashCode())
        BookSlot(book, x, x + wide * (if (face) 1.0 else 0.94), if (face) wide / COVER_RATIO else tall * (0.84 + tone % 5 * 0.035), face).also { x += wide + if (face) gap else 0.0 }
    }
}

// ------------------------------------------------------------------ Arrumar

/** Leva [item] até ([x], [z]) sem atravessar [others]: se o caminho está tapado, desliza pelo lado que estiver livre. */
fun slide(item: Footprint, x: Double, z: Double, others: List<Footprint>): Footprint {
    fun snap(v: Double) = Math.round(v / 0.05) * 0.05
    val goal = item.copy(x = snap(x), z = snap(z))
    fun free(f: Footprint) = others.none { overlap(f, it) }
    // Quem já começa sobreposto (dois cadastros no mesmo lugar) precisa poder sair.
    if (!free(item)) return goal
    return listOf(goal, item.copy(x = goal.x), item.copy(z = goal.z)).firstOrNull(::free) ?: item
}

/** Um lugar livre no piso, perto do meio da sala, para um móvel novo. */
fun freeSpot(item: Footprint, bounds: RoomBounds, others: List<Footprint>): Footprint {
    val c = bounds.center
    var best = item.copy(x = c.x, z = c.z); var nearest = Double.MAX_VALUE
    val w = item.width / 2; val d = item.depth / 2
    var x = bounds.minX + w
    while (x <= bounds.maxX - w) {
        var z = bounds.minZ + d
        while (z <= bounds.maxZ - d) {
            val spot = item.copy(x = Math.round(x * 20) / 20.0, z = Math.round(z * 20) / 20.0)
            val away = (spot.x - c.x) * (spot.x - c.x) + (spot.z - c.z) * (spot.z - c.z)
            // Uma folga em volta: a peça nova chega solta, sem encostar nas outras.
            val loose = spot.copy(width = spot.width + .2, depth = spot.depth + .2)
            if (away < nearest && others.none { overlap(loose, it) }) { best = spot; nearest = away }
            z += 0.25
        }
        x += 0.25
    }
    return best
}

/** O lugar livre mais perto de onde [item] está, a até [reach] metros. null se não couber por ali. */
fun nearestFit(item: Footprint, others: List<Footprint>, reach: Double = 1.2): Footprint? {
    if (others.none { overlap(item, it) }) return item
    val steps = (reach / 0.1).toInt()
    return (-steps..steps).flatMap { a -> (-steps..steps).map { b -> a * 0.1 to b * 0.1 } }.filter { (x, z) -> x * x + z * z <= reach * reach }
        .sortedBy { (x, z) -> x * x + z * z }.map { (x, z) -> item.copy(x = item.x + x, z = item.z + z) }.firstOrNull { spot -> others.none { overlap(spot, it) } }
}

/** Nove números que levam o retângulo [width]×[height] aos quatro cantos [q] (alto-esquerdo, alto-direito, baixo-direito, baixo-esquerdo). */
fun rectToQuad(width: Double, height: Double, q: FloatArray): DoubleArray? {
    val x0 = q[0].toDouble(); val y0 = q[1].toDouble(); val x1 = q[2].toDouble(); val y1 = q[3].toDouble()
    val x2 = q[4].toDouble(); val y2 = q[5].toDouble(); val x3 = q[6].toDouble(); val y3 = q[7].toDouble()
    val dx1 = x1 - x2; val dy1 = y1 - y2; val dx2 = x3 - x2; val dy2 = y3 - y2
    val sx = x0 - x1 + x2 - x3; val sy = y0 - y1 + y2 - y3
    val det = dx1 * dy2 - dx2 * dy1
    if (abs(det) < 1e-9 || width <= 0 || height <= 0) return null
    val g = (sx * dy2 - dx2 * sy) / det; val h = (dx1 * sy - sx * dy1) / det
    return doubleArrayOf(
        (x1 - x0 + g * x1) / width, (x3 - x0 + h * x3) / height, x0,
        (y1 - y0 + g * y1) / width, (y3 - y0 + h * y3) / height, y0,
        g / width, h / height, 1.0
    )
}
