package com.example.room

import com.example.data.BookEntity
import com.example.map.OrbitCamera
import com.example.map.ShelfCell
import com.example.map.Vec3
import com.example.map.project
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomMathTest {
    private fun shelf(key: String, x: Double, z: Double, turn: Double = 0.0, w: Double = 1.0, d: Double = 0.3) = Footprint(key, x, z, turn, w, d, 1.8)
    private fun book(id: Int, photo: Boolean = false) = BookEntity(
        id = id, title = "Livro $id", author = "", genre = "", year = 2000, location = "", photoPath = if (photo) "capa$id.jpg" else null, totalQuantity = 1, availableQuantity = 1
    )
    private val camera = OrbitCamera(Vec3(1.0, 0.5, -2.0), 33.0, 41.0, 7.0, 45.0)

    @Test fun projectsLikeTheMap_andTheTouchComesBackToTheSamePoint() {
        val view = RoomView(camera, 800.0, 600.0)
        val points = listOf(Vec3(0.3, 0.0, -1.0), Vec3(2.0, 0.0, -2.5), Vec3(1.0, 0.0, -3.0))
        val drawn = view.polygon(points)!!
        points.forEachIndexed { i, p ->
            val map = project(p, camera, 800.0, 600.0)!!
            assertEquals(map.x, drawn[i * 2].toDouble(), 0.01); assertEquals(map.y, drawn[i * 2 + 1].toDouble(), 0.01)
            val back = view.hit(map.x, map.y, Vec3.ZERO, Vec3(0.0, 1.0, 0.0))!!
            assertEquals(p.x, back.x, 1e-6); assertEquals(p.z, back.z, 1e-6)
        }
        val case = shelf("a", 1.0, -2.0, 20.0)
        val spot = case.local(0.2, 1.1, 0.15)
        val on = project(spot, camera, 800.0, 600.0)!!
        case.inside(view.hit(on.x, on.y, case.local(0.0, 0.0, 0.15), case.axisZ)!!).let { assertEquals(0.2, it.x, 1e-6); assertEquals(1.1, it.y, 1e-6) }
    }

    @Test fun whatPassesBehindTheViewerIsCut_notLost() {
        val view = RoomView(OrbitCamera(Vec3(0.0, 1.0, 0.0), 0.0, 5.0, 2.0, 45.0), 400.0, 400.0)
        val floor = listOf(Vec3(-9.0, 0.0, 9.0), Vec3(9.0, 0.0, 9.0), Vec3(9.0, 0.0, -9.0), Vec3(-9.0, 0.0, -9.0))
        assertNotNull(view.polygon(floor))
        assertTrue(view.polygon(floor)!!.all { it.isFinite() })
        assertEquals(null, view.polygon(floor.map { it.copy(z = it.z + 30) }))
    }

    @Test fun paintsFromBackToFront_evenWithALongShelfBesideAChair() {
        // O centro da estante comprida está mais longe que o da cadeira, mas ela passa na frente.
        val long = shelf("longa", 5.0, 0.0, w = 12.0); val chair = shelf("cadeira", -0.5, -0.6, w = 0.4, d = 0.4)
        val eye = Vec3(-1.0, 2.0, 5.0)
        assertEquals(listOf("cadeira", "longa"), paintOrder(listOf(long, chair), eye).map { it.key })
        assertEquals(listOf("longa", "cadeira"), paintOrder(listOf(chair, long), eye.copy(z = -5.0)).map { it.key })
        val rows = (0 until 5).map { shelf("$it", 0.0, it.toDouble()) }
        assertEquals(listOf("0", "1", "2", "3", "4"), paintOrder(rows.shuffled(java.util.Random(4)), Vec3(0.3, 2.0, 9.0)).map { it.key })
        // Peças no mesmo lugar não podem travar nem sumir.
        val piled = List(6) { shelf("$it", it * 0.1, 0.0, it * 30.0) }
        assertEquals(6, paintOrder(piled, eye).toSet().size)
    }

    @Test fun theWholeRoomFits_andSoDoesTheShelfInFront() {
        val shelves = listOf(shelf("a", 0.0, 0.0), shelf("b", 6.0, 3.0, 90.0, w = 2.0))
        val bounds = roomBounds(shelves)
        for (aspect in listOf(0.5, 1.0, 2.2)) {
            val view = RoomView(roomCamera(bounds, shelves, aspect), 1000 * aspect, 1000.0)
            shelves.flatMap { f -> f.corners() + f.corners().map { it.copy(y = f.height) } }.let { view.polygon(it) }!!.toList().chunked(2).forEach { (x, y) -> assertTrue("$x $y", x in -1f..(1000 * aspect + 1).toFloat() && y in -1f..1001f) }
            val near = RoomView(shelfCamera(shelves[1], aspect), 1000 * aspect, 1000.0)
            near.polygon(listOf(shelves[1].local(-1.0, 0.0, .15), shelves[1].local(1.0, 0.0, .15), shelves[1].local(1.0, 1.8, .15), shelves[1].local(-1.0, 1.8, .15)))!!
                .toList().chunked(2).forEach { (x, y) -> assertTrue("$x $y", x in -1f..(1000 * aspect + 1).toFloat() && y in -1f..1001f) }
        }
        assertTrue(roomBounds(emptyList()).let { it.maxX - it.minX >= 5 && it.maxZ - it.minZ >= 4 })
    }

    @Test fun theCameraTurnsTheShortWay() {
        val a = OrbitCamera(Vec3.ZERO, 350.0, 50.0, 9.0); val b = OrbitCamera(Vec3(2.0, 0.0, 0.0), 10.0, 6.0, 3.0)
        assertEquals(360.0, between(a, b, 0.5).yawDeg, 1e-9)
        assertEquals(6.0, between(a, b, 1.0).pitchDeg, 1e-9)
        assertEquals(1.0, between(a, b, 0.5).target.x, 1e-9)
    }

    @Test fun everyCellIsInsideTheCase_andTheTouchFindsIt() {
        val case = CaseShape(shelf("a", 0.0, 0.0, w = 2.4), 6, 3)
        for (level in 1..6) for (column in 1..3) {
            val space = case.space(ShelfCell(level, column))
            assertTrue(space.width > 0.7 && space.height > 0.2 && space.left > -1.2 && space.right < 1.2 && space.top < 1.8)
            assertEquals(ShelfCell(level, column), case.cellAt((space.left + space.right) / 2, (space.bottom + space.top) / 2))
        }
        assertEquals(null, case.cellAt(1.3, 1.0))
        assertEquals(ShelfCell(1, 1), case.cellAt(-1.19, 0.01))
    }

    @Test fun coversFaceOutWhileTheyFit_andTheRestShowsTheSpine() {
        val few = bookSlots((1..3).map { book(it) }, 0.95, 0.32)
        assertTrue(few.all { it.facing })
        val many = bookSlots((1..14).map { book(it, photo = it > 10) }, 0.95, 0.32)
        assertEquals(14, many.size)
        assertTrue(many.count { it.facing } in 1..4)
        assertTrue("a capa fica com quem tem foto", many.filter { it.facing }.all { it.book.id > 10 })
        for (n in listOf(1, 5, 9, 30, 200)) {
            val slots = bookSlots((1..n).map { book(it) }, 0.95, 0.32)
            assertTrue("$n", slots.last().to <= 0.95 + 1e-9)
            slots.zipWithNext { a, b -> assertTrue(a.to <= b.from + 1e-9) }
        }
        val packed = bookSlots((1..60).map { book(it) }, 0.95, 0.32, preferred = 40)
        assertTrue("o procurado sempre mostra a capa", packed.single { it.book.id == 40 }.facing)
        assertTrue(bookSlots(emptyList(), 1.0, 1.0).isEmpty())
    }

    @Test fun draggingStopsAtOtherPieces_butSlidesAlongThem() {
        val wall = shelf("parede", 0.0, 0.0, w = 4.0)
        val table = shelf("mesa", 0.0, 2.0, w = 1.0, d = 1.0)
        assertEquals(table.copy(x = 1.0, z = 1.0), slide(table, 1.0, 1.0, listOf(wall)))
        slide(table, 0.5, 0.2, listOf(wall)).let { assertEquals(0.5, it.x, 1e-9); assertEquals(2.0, it.z, 1e-9) }
        // Duas peças que já estavam no mesmo lugar conseguem se separar.
        val stuck = table.copy(z = 0.1)
        assertEquals(0.3, slide(stuck, 0.3, 0.1, listOf(wall)).x, 1e-9)
        assertFalse(overlap(shelf("a", 0.0, 0.0), shelf("b", 1.0, 0.0)))
        assertTrue(overlap(shelf("a", 0.0, 0.0), shelf("b", 0.9, 0.0)))
    }

    @Test fun aNewPieceLandsOnFreeFloor() {
        val shelves = listOf(shelf("a", 0.0, 0.0), shelf("b", 0.0, 1.0))
        val spot = freeSpot(shelf("nova", 0.0, 0.0, w = 1.4, d = 0.8), roomBounds(shelves), shelves)
        assertTrue(shelves.none { overlap(it, spot) })
    }

    @Test fun aPictureReachesTheFourCorners() {
        val quad = floatArrayOf(10f, 20f, 110f, 35f, 100f, 160f, 5f, 190f)
        val m = rectToQuad(40.0, 60.0, quad)!!
        listOf(0.0 to 0.0, 40.0 to 0.0, 40.0 to 60.0, 0.0 to 60.0).forEachIndexed { i, (x, y) ->
            val w = m[6] * x + m[7] * y + m[8]
            assertTrue(abs((m[0] * x + m[1] * y + m[2]) / w - quad[i * 2]) < 1e-3)
            assertTrue(abs((m[3] * x + m[4] * y + m[5]) / w - quad[i * 2 + 1]) < 1e-3)
        }
        assertEquals(null, rectToQuad(40.0, 60.0, FloatArray(8)))
    }

    @Test fun turningBesideAnotherPiece_stepsAsideOrRefuses() {
        val shelf = Footprint("a", 0.0, 0.0, 0.0, 2.0, 0.3, 1.8)
        val table = Footprint("m", 0.0, 0.6, 90.0, 1.2, 0.6, 0.75)
        assertTrue(overlap(table, shelf))
        val spot = nearestFit(table, listOf(shelf))!!
        assertFalse(overlap(spot, shelf))
        assertTrue(kotlin.math.hypot(spot.x - table.x, spot.z - table.z) < 0.5)
        assertEquals(shelf, nearestFit(shelf, emptyList()))
        // Num canto cercado por todos os lados não há para onde ir.
        assertEquals(null, nearestFit(table, listOf(Footprint("b", 0.0, 0.0, 0.0, 9.0, 9.0, 1.0))))
    }

    @Test fun rowOfSpines_opensTheOneInTheMiddle() {
        val row = SpineLayout(count = 40, turn = 7f, width = 1000f, height = 380f)
        assertEquals(1f, row.openness(7)); assertEquals(0f, row.openness(6))
        assertEquals(500f, row.left(7) + row.widthOf(7) / 2, 1f)
        assertTrue(row.widthOf(7) > row.widthOf(6) * 3)
        // Um livro começa onde o outro termina, e o toque acha o livro certo.
        row.visible.sorted().zipWithNext { a, b -> assertEquals(row.left(a) + row.widthOf(a), row.left(b), 0.5f) }
        assertEquals(7, row.at(500f)); assertEquals(6, row.at(row.left(7) - 3f)); assertTrue(row.visible.size < 40)
        // No meio do caminho os dois estão abertos pela metade, e a fila não pula.
        val half = SpineLayout(40, 7.5f, 1000f, 380f)
        assertEquals(half.openness(7), half.openness(8), 0.001f)
        assertEquals(500f, half.left(8), 1f)
        assertEquals(listOf(0), SpineLayout(1, 0f, 1000f, 380f).visible)
    }
}
