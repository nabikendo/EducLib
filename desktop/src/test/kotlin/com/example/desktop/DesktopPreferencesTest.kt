package com.example.desktop

import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopPreferencesTest {
    private val dir = Files.createTempDirectory("educlib-prefs")

    @Test fun everythingStartsOff_andChoicesSurviveRestart() {
        val first = DesktopPreferences(dir)
        assertFalse(first.welcomeDone || first.overdueNotice || first.dailyCopy || first.updateCheck)
        first.overdueNotice = true
        first.welcomeDone = true
        first.updateCheck = true
        first.updateCheck = false
        first.keyboard = com.example.keyboard.KeyboardTheme.EBANO
        val again = DesktopPreferences(dir)
        assertTrue(again.overdueNotice && again.welcomeDone)
        assertEquals(com.example.keyboard.KeyboardTheme.EBANO, again.keyboard)
        assertFalse(again.updateCheck || again.dailyCopy)
    }

    @Test fun inventoryFromOlderVersions_movesToTheLibraryData_onlyAfterItIsSaved() {
        val state = com.example.tools.InventoryState("n1", 5, null, null, mapOf("u1" to com.example.tools.BookCount(2, 3), "#7" to com.example.tools.BookCount(1, 1)), setOf("u9"))
        Files.writeString(dir.resolve("preferencias.properties"), "aviso_atrasos=sim\ninventario=${state.encode()}\n")
        runCatching { DesktopPreferences(dir).moveInventory { error("disco cheio") } }
        val moved = mutableListOf<com.example.tools.InventoryState>()
        DesktopPreferences(dir).moveInventory(moved::add)
        assertEquals(listOf(state), moved)
        DesktopPreferences(dir).moveInventory(moved::add)
        assertEquals(1, moved.size)
        assertTrue(DesktopPreferences(dir).overdueNotice)
    }

    @Test fun textSizeStartsNormal_andSurvivesRestart() {
        assertEquals(com.example.ui.theme.TextSize.NORMAL, DesktopPreferences(dir).textSize)
        DesktopPreferences(dir).textSize = com.example.ui.theme.TextSize.ENORME
        assertEquals(com.example.ui.theme.TextSize.ENORME, DesktopPreferences(dir).textSize)
    }

    @Test fun damagedFile_doesNotStopTheApp() {
        Files.writeString(dir.resolve("preferencias.properties"), "aviso_atrasos=\\u12")
        assertFalse(DesktopPreferences(dir).overdueNotice)
    }

    @Test fun oneCopyPerDay_andOldOnesLeave_butOtherFilesStay() {
        val start = LocalDate.of(2026, 12, 1)
        val mine = Files.createDirectories(DailyCopies.folder(dir)).resolve("biblioteca-antes-da-reforma.json")
        Files.writeString(mine, "minha")
        repeat(10) { assertTrue(DailyCopies.run(dir, "dia $it".toByteArray(), start.plusDays(it.toLong()))) }
        assertFalse(DailyCopies.run(dir, "outra".toByteArray(), start.plusDays(9)))
        val names = Files.list(DailyCopies.folder(dir)).use { f -> f.map { it.fileName.toString() }.toList() }.sorted()
        assertEquals(DailyCopies.KEEP + 1, names.size)
        assertTrue("biblioteca-2026-12-10.json" in names && "biblioteca-2026-12-03.json" !in names)
        assertEquals("dia 9", Files.readString(DailyCopies.folder(dir).resolve("biblioteca-2026-12-10.json")))
        assertEquals("minha", Files.readString(mine))
    }
}
