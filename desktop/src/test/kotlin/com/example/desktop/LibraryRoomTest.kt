package com.example.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.example.data.BookEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.map.ShelfCell
import com.example.map.Vec3
import com.example.map.formatCellCoordinate
import com.example.room.CaseShape
import com.example.room.LibraryRoom
import com.example.room.RoomActions
import com.example.room.RoomState
import com.example.room.RoomView
import com.example.room.footprint
import com.example.room.shelfKey
import com.example.map.layoutShelves
import com.example.tools.FurnitureKind
import com.example.tools.SchoolRecords
import com.example.tools.ShelfColor
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A sala virtual com o dedo de verdade: chegar perto, abrir e mover livros, arrastar, pintar e mobiliar. */
@OptIn(ExperimentalTestApi::class)
class LibraryRoomTest {
    @get:Rule val rule = createComposeRule()
    private val state = RoomState()
    // A segunda estante ainda não tem lugar na planta.
    private var shelves by mutableStateOf(listOf(ShelfEntity(1, "Literatura", mapX = 0.0, mapZ = 0.0, uid = "a"), ShelfEntity(2, "Infantil", levelCount = 3, columnCount = 2, widthM = 1.6, uid = "b")))
    private val positions = shelves.flatMap { s -> (1..s.levelCount).flatMap { l -> (1..s.columnCount).map { c -> ShelfPositionEntity(s.id * 100 + l * 10 + c, s.id, 2, formatCellCoordinate(l, c, s.columnCount)) } } }
    private var books by mutableStateOf(listOf(book(1, "Iracema", 231), book(2, "Senhora", 231), book(3, "Helena", 111)))
    private var records by mutableStateOf(SchoolRecords.NONE)
    private val opened = mutableListOf<String>()
    private val cells = mutableListOf<ShelfCell>()

    private fun book(id: Int, title: String, position: Int) = BookEntity(id = id, title = title, author = "Autor", genre = "", year = 2000, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1, posicaoEstanteId = position)

    private fun show() {
        rule.setContent {
            DesktopTheme(null) {
                LibraryRoom(
                    shelves, positions, books, records, { _, _ -> null },
                    RoomActions(
                        onSaveShelves = { list -> shelves = shelves.map { old -> list.firstOrNull { it.id == old.id } ?: old } },
                        onRecords = { change -> records = change(records, 10) },
                        onMoveBook = { b, s, c -> books = books.map { if (it.id == b.id) it.copy(posicaoEstanteId = s.id * 100 + c.level * 10 + c.column) else it } },
                        onOpenBook = { opened += it.title }, onOpenCell = { _, c -> cells += c }
                    ),
                    onClose = {}, Modifier.fillMaxSize(), animate = false, state = state
                )
            }
        }
        rule.waitForIdle()
    }
    private fun scene() = rule.onNode(hasContentDescription("Sala virtual com", substring = true) or hasContentDescription("de frente, com", substring = true))
    private fun shelfButton(name: String) = rule.onNode(hasText(name) and hasClickAction())

    /** Onde um ponto da estante da frente aparece na tela. */
    private fun onScreen(shelfId: Int, cell: ShelfCell, along: Double): Offset {
        val size = scene().fetchSemanticsNode().size
        val shelf = shelves.first { it.id == shelfId }; val foot = layoutShelves(shelves).first { it.shelfId == shelfId }.footprint()
        val shape = CaseShape(foot, shelf.levelCount, shelf.columnCount); val space = shape.space(cell)
        val point = foot.local(space.left + along, space.bottom + .08, shape.bookFront)
        return RoomView(state.camera!!, size.width.toDouble(), size.height.toDouble()).polygon(List(3) { point })!!.let { Offset(it[0], it[1]) }
    }

    @Test fun tappingAShelfBringsItToTheFront_andItsBooksOpen() {
        show()
        scene().performTouchInput { click(state.plates.getValue(shelfKey(2)).center) }
        rule.waitForIdle()
        assertEquals(2, state.frontId)
        scene().performTouchInput { click(onScreen(2, ShelfCell(3, 1), .05)) }
        scene().performTouchInput { click(onScreen(2, ShelfCell(1, 2), .3)) }
        rule.waitForIdle()
        assertEquals(listOf("Iracema") to listOf(ShelfCell(1, 2)), opened to cells)

        rule.onNodeWithContentDescription("Ver a sala toda").performClick()
        rule.waitForIdle()
        assertNull(state.frontId)
    }

    @Test fun holdingABookAndDraggingItChangesItsShelf() {
        show()
        shelfButton("Infantil").performClick()
        rule.waitForIdle()
        val from = onScreen(2, ShelfCell(3, 1), .05); val to = onScreen(2, ShelfCell(1, 2), .3)
        scene().performTouchInput { down(from); advanceEventTime(900) }
        rule.mainClock.advanceTimeBy(900)
        scene().performTouchInput { moveTo((from + to) / 2f); moveTo(to); up() }
        rule.waitForIdle()
        assertEquals(212, books.first { it.title == "Iracema" }.posicaoEstanteId)
        assertEquals(231, books.first { it.title == "Senhora" }.posicaoEstanteId)
        rule.onNodeWithText("“Iracema” agora fica em Infantil, prateleira 1 · coluna 2.").assertExists()
        // Um arrasto rápido só gira a vista: nenhum livro sai do lugar sem querer.
        val before = books
        scene().performTouchInput { down(to); moveTo(from); up() }
        rule.waitForIdle()
        assertEquals(before, books)
    }

    @Test fun rowBelowTurnsTheBooks_andTheMiddleOneOpens() {
        show()
        shelfButton("Infantil").performClick()
        rule.waitForIdle()
        val row = rule.onNodeWithTag("spine_row")
        row.assertContentDescriptionContains("Livro 1 de 2: Iracema", substring = true)
        rule.onNodeWithContentDescription("Próximo livro").performClick()
        rule.waitForIdle()
        row.assertContentDescriptionContains("Livro 2 de 2: Senhora", substring = true)
        assertEquals(2, state.lookingAt)
        row.performClick()
        rule.waitForIdle()
        assertEquals(listOf("Senhora"), opened)
    }

    @Test fun searchTakesYouToTheBook() {
        show()
        rule.onNodeWithText("Onde está o livro?").performTextInput("helena")
        rule.waitForIdle()
        rule.onNode(hasText("Helena", substring = true) and hasClickAction()).performClick()
        rule.waitForIdle()
        assertEquals(1 to 3, state.frontId to state.foundBook)
    }

    @Test fun arrangingMovesTheShelf_keepsTheOthersInPlace_andPaintsIt() {
        show()
        val guessed = layoutShelves(shelves).first { it.shelfId == 2 }.footprint()
        rule.onNodeWithText("Arrumar").performClick()
        rule.waitForIdle()
        val name = state.plates.getValue(shelfKey(1)).center
        scene().performTouchInput { down(name); moveBy(Offset(0f, 60f)); moveBy(Offset(0f, 60f)); up() }
        rule.waitForIdle()
        val (first, second) = shelves
        assertTrue(first.mapX != 0.0 || first.mapZ != 0.0)
        assertEquals("manual", first.layoutSource)
        // A que ainda não tinha lugar fica onde já aparecia, em vez de pular.
        assertEquals(guessed.x, second.mapX!!, .011); assertEquals(guessed.z, second.mapZ!!, .011)

        rule.onNodeWithContentDescription("Cor azul").performClick()
        rule.onNodeWithContentDescription("Girar 90 graus").performClick()
        rule.waitForIdle()
        assertEquals(ShelfColor.BLUE, records.colorOf("a"))
        assertEquals(90.0, shelves.first().rotationDeg)
    }

    @Test fun furnitureComesInFree_andGoesAway() {
        show()
        rule.onNodeWithText("Arrumar").performClick()
        rule.onNodeWithText("Mesa redonda").performClick()
        rule.onNodeWithText("Cadeira").performClick()
        rule.waitForIdle()
        val feet = records.activeFurniture.map { it.footprint() } + layoutShelves(shelves).map { it.footprint() }
        assertEquals(setOf(FurnitureKind.ROUND_TABLE, FurnitureKind.CHAIR), records.activeFurniture.map { it.kind }.toSet())
        for (i in feet.indices) for (j in 0 until i) assertTrue(!com.example.room.overlap(feet[i], feet[j]), "${feet[i]} encosta em ${feet[j]}")
        rule.onNodeWithContentDescription("Tirar cadeira da sala").performClick()
        rule.waitForIdle()
        assertEquals(listOf(FurnitureKind.ROUND_TABLE), records.activeFurniture.map { it.kind })
    }

    /** A fila do Acervo passa por muito mais livros do que as capas que ficam guardadas: elas têm de continuar chegando. */
    @Test fun aLongRowKeepsBringingCovers_andAFlickPassesSeveralBooks() {
        val many = List(300) { book(it + 1, "Livro ${it + 1}", 0) }
        val asked = java.util.Collections.synchronizedSet(mutableSetOf<Int>())
        var expanded by mutableStateOf(true)
        rule.setContent {
            DesktopTheme(null) {
                val art = com.example.room.rememberCoverArt { b, _ -> asked += b.id; null }
                com.example.room.CatalogSpines(many, emptyList(), emptyList(), art, order = 0, expanded = expanded, onExpand = { expanded = it }, animate = true, onOpen = { opened += it.title })
            }
        }
        fun at() = Regex("Livro (\\d+) de 300").find(rule.onNodeWithTag("spine_row").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].single())!!.groupValues[1].toInt()
        rule.onNodeWithTag("spine_row").performTouchInput { down(center); repeat(5) { moveBy(Offset(-30f, 0f), delayMillis = 12) }; up() }
        rule.waitForIdle()
        val afterFlick = at()
        assertTrue(afterFlick in 5..40, "parou no $afterFlick")
        repeat(120) { rule.onNodeWithContentDescription("Próximo livro").performClick() }
        rule.waitForIdle(); repeat(20) { Thread.sleep(20); rule.waitForIdle() }
        assertEquals(afterFlick + 120, at())
        assertTrue(afterFlick + 120 in asked)
    }
}
