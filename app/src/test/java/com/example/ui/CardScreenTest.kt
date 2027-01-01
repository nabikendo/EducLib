package com.example.ui

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.BorrowerEntity
import com.example.print.CardFormat
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** O tamanho da carteirinha e o que vai junto com ela ao enviar. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class CardScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val ana = BorrowerEntity(id = 1, name = "Ana Beatriz Souza", type = "Aluno", identifier = "2024001", classRoom = "7º A")

    @Before @After fun startWithTheTicket() = AppPrefs.setCardFormat(rule.activity, CardFormat.TICKET)

    /** O FileProvider guarda a pasta do app para sempre, e aqui cada teste tem a sua: sem isto, o segundo que envia não acha o arquivo. */
    @Before fun forgetThePreviousFolder() {
        val cache = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>
        synchronized(cache) { cache.clear() }
    }

    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun picture(name: String) = rule.onNode(isDialog()).captureRoboImage("build/telas/$name.png")

    @Test fun choosingTheCard_changesThePreview_isRemembered_andGoesWithTheSteps() {
        rule.setContent { MyApplicationTheme { CarteirinhaDialog(ana) {} } }
        rule.waitUntil(8_000) { shows("Pronta para ler") }
        picture("carteirinha-bilhete")
        rule.onNodeWithTag("card_format_Cartão").performClick()
        rule.waitForIdle()
        assertTrue(shows("cabe na carteira"))
        assertTrue("trocar o tamanho não recomeça a animação", shows("Pronta para ler"))
        assertEquals(CardFormat.BANK, AppPrefs.cardFormat)
        assertTrue("fica guardado", rule.activity.getSharedPreferences("educlib_padronizacao", 0).getBoolean("carteirinha_cartao", false))
        picture("carteirinha-cartao")

        rule.onNodeWithText("Enviar").performClick()
        var sent: Intent? = null
        rule.waitUntil(8_000) { rule.waitForIdle(); sent = sent ?: shadowOf(rule.activity).nextStartedActivity; sent != null }
        val send = sent!!.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("image/png", send.type)
        assertNotNull(send.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java))
        assertTrue(send.getStringExtra(Intent.EXTRA_TEXT).orEmpty().contains("Adicionar à Carteira"))
    }

    @Test fun aClass_takesFewerSheetsAsCards() {
        val people = (1..9).map { ana.copy(id = it, name = "Aluno $it", identifier = "20240$it") }
        rule.setContent { MyApplicationTheme { PrintTicketsDialog(people, people) {} } }
        assertTrue(shows("9 carteirinhas em 2 folhas A4"))
        rule.onNodeWithTag("card_format_Cartão").performClick()
        rule.waitForIdle()
        assertTrue(shows("9 carteirinhas em 1 folha A4"))
        picture("carteirinhas-turma")
    }

    @Test @Config(qualifiers = "w384dp-h800dp-xhdpi") fun onACommonPhone_theCodeAndTheSizesShowWithoutScrolling() {
        rule.setContent { MyApplicationTheme { CarteirinhaDialog(ana) {} } }
        rule.waitUntil(8_000) { shows("Pronta para ler") }
        picture("carteirinha-celular-comum")
        rule.onNodeWithText("Pronta para ler").assertIsDisplayed()
        rule.onNodeWithTag("card_format_Cartão").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun onASmallPhone_theButtonsStayOnScreen() {
        rule.setContent { MyApplicationTheme { CarteirinhaDialog(ana) {} } }
        rule.waitUntil(8_000) { shows("Enviar") }
        picture("carteirinha-celular-pequeno")
        val button = rule.onNodeWithText("Enviar").fetchSemanticsNode().boundsInRoot
        val dialog = rule.onNode(isDialog()).fetchSemanticsNode().boundsInRoot
        assertTrue("$button em $dialog", button.height > 0 && button.bottom <= dialog.bottom)
    }
}
