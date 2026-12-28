package com.example.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.example.data.BookEntity
import com.example.data.CatalogFilter
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A vitrine do Acervo no tablet: destaques, fileiras e busca sobre o fundo escuro. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-xhdpi", sdk = [35])
class CatalogShowcaseScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun book(id: Int, title: String, genre: String, available: Int = 2) = BookEntity(
        id = id,
        title = title,
        author = "Autora Exemplo",
        genre = genre,
        year = 2021,
        location = "A1",
        photoPath = null,
        totalQuantity = 3,
        availableQuantity = available
    )

    @Test fun showcaseShowsFeaturedRowsAndSearch() {
        val books = listOf(
            book(1, "O Jardim das Marés", "Romance"),
            book(2, "Cartas do Interior", "Romance"),
            book(3, "A Casa Amarela", "Romance"),
            book(4, "Poemas do Rio", "Poesia"),
            book(5, "Versos da Manhã", "Poesia"),
            book(6, "Noite Sem Lua", "Poesia", available = 0),
            book(7, "O Mapa Perdido", "Aventura"),
            book(8, "Ilha dos Ventos", "Aventura")
        )
        rule.setContent {
            MyApplicationTheme {
                TabletCatalogShowcase(
                    books = books,
                    orderedBooks = books,
                    browsing = true,
                    searchQuery = "",
                    onQueryChange = {},
                    onScan = {},
                    status = "Todos",
                    onStatus = {},
                    catalogFilter = CatalogFilter(),
                    onOpenFilters = {},
                    onCatalogFilterChange = {},
                    onAddBook = {},
                    onOpenShelves = {},
                    onPrintLabels = {},
                    loanCounts = mapOf(1 to 12, 7 to 8, 4 to 5),
                    overdueIds = setOf(6),
                    shelfTextFor = { null },
                    onBookClick = {},
                    onLoan = {},
                    onEdit = {},
                    onDelete = {},
                    onClearFilters = {}
                )
            }
        }
        rule.onNodeWithTag("catalog_showcase").assertExists()
        rule.onNodeWithTag("search_books_input").assertExists()
        rule.onNodeWithText("Destaques").assertExists()
        rule.onNodeWithText("Em alta na biblioteca").assertExists()
        rule.onRoot().captureRoboImage("build/telas/vitrine-tablet.png")
    }
}
