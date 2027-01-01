package com.example.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.example.data.AppDatabase
import com.example.data.BorrowerEntity
import com.example.data.LibraryRepository
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Ajustes por assunto, e o aviso com "Desfazer". */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi", sdk = [35])
class SettingsTopicsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var repository: LibraryRepository

    private fun model(): LibraryViewModel {
        repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        return LibraryViewModel(repository)
    }
    private fun settings() { val m = model(); rule.setContent { MyApplicationTheme { SettingsTab(m) } }; rule.waitForIdle() }
    private fun there(text: String) = rule.onNodeWithText(text).assertExists()
    private fun gone(text: String) = rule.onNodeWithText(text).assertDoesNotExist()
    private fun topic(t: SettingsTopic) { rule.onNodeWithTag("ajustes_${t.name.lowercase()}").performClick(); rule.waitForIdle() }
    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    private fun shot(name: String) = rule.onRoot().captureRoboImage("build/telas/$name.png")

    @After fun clean() { SettingsLink.place = null }

    @Test fun theMainScreenHasOnlyTopics_andEachOneOpensItsItems() {
        settings()
        SettingsTopic.entries.forEach { there(it.title) }
        listOf("Relatórios", "Inventário", "Tema", "Cópia de segurança", "Atualizações").forEach(::gone)
        shot("ajustes_assuntos")

        topic(SettingsTopic.BIBLIOTECA)
        listOf("Relatórios", "Inventário", "Baixas", "Consulta pelo celular", "Virada de ano", "Buscar resumos na internet").forEach(::there)
        gone("Tema"); shot("ajustes_biblioteca")
        rule.onNodeWithTag("buscar_resumos").performClick(); assertEquals(false, AppPrefs.findSummaries)
        rule.onNodeWithTag("buscar_resumos").performClick(); assertTrue(AppPrefs.findSummaries)
        rule.onNodeWithText("Baixas").performClick(); rule.waitForIdle()
        gone("Inventário"); there("Biblioteca") // o botão de voltar diz para onde vai
        rule.onNodeWithTag("ajustes_voltar").performClick(); rule.waitForIdle()
        there("Inventário"); back(); gone("Inventário"); there("Aparência")
    }

    @Test fun everyPageIsInsideItsTopic() {
        settings()
        SettingsTopic.entries.forEach { t ->
            topic(t)
            // "Sobre o EducLib" e "Agradecimentos e licenças" abrem a mesma tela.
            SettingsPage.entries.filter { it.topic == t }.forEach { there(it.title) }
            back()
        }
    }

    @Test fun fromAboutToPrivacy_backReturnsStepByStep() {
        settings()
        rule.runOnUiThread { SettingsLink.place = settingsPlaces.first { it.page == SettingsPage.PRIVACIDADE } }; rule.waitForIdle()
        there("Privacidade"); assertNull(SettingsLink.place); back()
        there("Novidades desta versão"); back(); there("Empréstimos")
        rule.runOnUiThread { SettingsLink.place = settingsPlaces.first { it.label == "Modo balcão" } }; rule.waitForIdle()
        there("Modo balcão"); there("Dias sem aula")
    }

    private fun lines(text: String): Int {
        val out = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(out)
        return out.single().lineCount
    }

    @Test fun aLongValueGoesBelow_insteadOfSplittingTheTitle() {
        rule.setContent { MyApplicationTheme { SettingsGroup(androidx.compose.ui.Modifier.padding(horizontal = 20.dp)) {
            SettingsRow(SettingsTopic.SOBRE.icon, "Atualizações", value = "Versão 17.10.0-r8teste", onClick = {})
            SettingsRow(SettingsTopic.SOBRE.icon, "Teclado", value = "Do aparelho", onClick = {})
        } } }
        fun top(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().top
        assertEquals(1, lines("Atualizações")); assertEquals(1, lines("Versão 17.10.0-r8teste"))
        assertTrue(top("Versão 17.10.0-r8teste") - top("Atualizações") > 15.dp)
        assertTrue("curto, fica ao lado", kotlin.math.abs((top("Do aparelho") - top("Teclado")).value) < 6f)
        shot("ajustes_valor_longo")
    }

    @Test @Config(fontScale = 1.6f) fun largeText() { settings(); shot("ajustes_letra_grande"); topic(SettingsTopic.EMPRESTIMOS); shot("ajustes_emprestimos_letra_grande") }
    @Test fun dark() {
        com.example.ui.theme.Appearance.setMode(rule.activity, com.example.ui.theme.AppMode.ESCURO)
        settings(); shot("ajustes_escuro"); topic(SettingsTopic.SOBRE); shot("ajustes_sobre_escuro")
        com.example.ui.theme.Appearance.setMode(rule.activity, com.example.ui.theme.AppMode.CLARO)
    }

    @Test @Config(qualifiers = "w1100dp-h700dp-hdpi") fun onTheTablet_theTopicsStayOnTheLeft() {
        settings()
        there("Inventário"); topic(SettingsTopic.EMPRESTIMOS); there("Dias sem aula"); gone("Inventário"); shot("ajustes_tablet")
        rule.onNodeWithText("Dias sem aula").performClick(); rule.waitForIdle()
        there("Aparelho e ajuda"); rule.onNodeWithTag("ajustes_voltar").assertExists(); shot("ajustes_tablet_item"); back(); there("Modo balcão")
    }

    // --- aviso com "Desfazer"

    private fun deleteReader(): LibraryViewModel {
        val m = model()
        runBlocking { repository.insertBorrower(BorrowerEntity(id = 1, name = "Ana Souza", type = "Aluno", identifier = "1", classRoom = "7º A")) }
        val focused = object : androidx.compose.ui.platform.WindowInfo { override val isWindowFocused = true }
        rule.setContent { MyApplicationTheme { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalWindowInfo provides focused) { UndoBar(m, com.example.glass.rememberGlassState()) } } }
        val ana = runBlocking { repository.createBackupSnapshot() }.borrowers.single()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { m.deleteBorrower(rule.activity, ana) }
        val end = System.nanoTime() + 10_000_000_000
        while (m.undo.value == null) { assertTrue("demorou demais", System.nanoTime() < end); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(5) }
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithTag("desfazer").assertExists()
        return m
    }

    @Test fun theDeleteMessageLeavesInFourSeconds() {
        val m = deleteReader()
        rule.mainClock.advanceTimeBy(2_500); assertNotNull(m.undo.value)
        rule.mainClock.advanceTimeBy(1_500); assertNull(m.undo.value)
    }

    @Test fun swipingTakesTheMessageAway() {
        val m = deleteReader(); shot("aviso_excluido")
        rule.onNodeWithText("excluído", substring = true).performTouchInput { swipeRight(startX = 5f, endX = 80f) }
        rule.mainClock.advanceTimeBy(100); assertNotNull("um toque torto não tira", m.undo.value)
        rule.onNodeWithText("excluído", substring = true).performTouchInput { swipeRight(startX = 5f, endX = 400f) }
        rule.mainClock.advanceTimeBy(100); assertNull(m.undo.value)
    }
}
