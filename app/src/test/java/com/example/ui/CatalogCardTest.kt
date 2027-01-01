package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.example.data.BookEntity
import com.example.ui.theme.AppMode
import com.example.ui.theme.AppStyle
import com.example.ui.theme.Appearance
import com.example.ui.theme.ChoiceGroup
import com.example.ui.theme.MyApplicationTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** O cartão do Acervo no celular e os botões de escolha: nada coberto pelo botão +, nada repetido e nada cortado. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class CatalogCardTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @After fun restore() { Appearance.setStyle(rule.activity, AppStyle.VIDRO) }

    private fun card(location: String) = rule.setContent {
        MyApplicationTheme {
            Box(Modifier.padding(horizontal = 20.dp)) {
                BookCard(
                    BookEntity(title = "Iracema", author = "José de Alencar", genre = "Romance", year = 1865, location = location, photoPath = null, totalQuantity = 2, availableQuantity = 2),
                    onEdit = {}, onDelete = {}, onLoan = {}, onCardClick = {}
                )
            }
        }
    }

    @Test fun lendButtonStaysAwayFromTheFloatingButton() {
        card("Corredor B")
        // O + tem até 60 dp e fica a 20 dp da borda da tela.
        val end = rule.onNode(hasText("Emprestar") and hasClickAction(), useUnmergedTree = false).getUnclippedBoundsInRoot().right
        assertTrue("o botão vai até $end", end <= 411.dp - 92.dp)
        rule.onNodeWithText("Corredor B · 1865", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun cardWithoutPlaceShowsOnlyTheYear() {
        card("  ")
        rule.onNodeWithText("1865", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Sem lugar", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    private fun choicesFit(style: AppStyle, labels: List<String>) {
        Appearance.setStyle(rule.activity, style)
        rule.setContent { MyApplicationTheme { Box(Modifier.padding(horizontal = 20.dp)) { ChoiceGroup(labels, 0) {} } } }
        labels.forEach { label ->
            val layouts = mutableListOf<TextLayoutResult>()
            val node = rule.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
            node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
            val needed = layouts.single().multiParagraph.maxIntrinsicWidth
            assertTrue("\"$label\" precisa de $needed px e tem ${node.size.width}", node.size.width >= needed - 1f)
        }
    }

    // A primeira opção é a marcada, o caso mais apertado: o ✓ divide o espaço com o texto.
    @Test fun themeChoicesFitInGlass() = choicesFit(AppStyle.VIDRO, AppMode.entries.map { it.label })
    @Test fun themeChoicesFitInExpressive() = choicesFit(AppStyle.EXPRESSIVE, AppMode.entries.map { it.label })
    @Test fun languageChoicesFitInGlass() = choicesFit(AppStyle.VIDRO, AppLanguage.entries.map { it.label })
    @Test fun languageChoicesFitInExpressive() = choicesFit(AppStyle.EXPRESSIVE, AppLanguage.entries.map { it.label })
}
