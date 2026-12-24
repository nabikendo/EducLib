package com.example.desktop

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopNewsTest {
    private val dir = Files.createTempDirectory("educlib-news")

    /** O programa leva o arquivo de novidades, com o texto da versão que está sendo compilada. */
    @Test fun programCarriesTheNotesOfThisVersion() {
        val notes = DesktopNews.installed()
        assertNotNull(notes, "Escreva \"### Computador ${AppVersion.NAME}\" em novidades/NOVIDADES.md.")
        assertTrue(notes.blocks.isNotEmpty())
    }

    @Test fun resourceIsTheRepositoryFile() {
        val bundled = DesktopNews::class.java.getResourceAsStream(DesktopNews.RESOURCE)!!.bufferedReader().use { it.readText() }
        assertEquals(java.io.File("../novidades/NOVIDADES.md").readText(), bundled)
    }

    @Test fun updateFromAnOlderVersion_showsOnce() {
        val prefs = DesktopPreferences(dir)
        assertNull(prefs.lastSeenNews)
        val first = DesktopNews.pending(prefs)
        assertEquals(AppVersion.NAME, first.first().version)
        prefs.lastSeenNews = AppVersion.NAME
        assertTrue(DesktopNews.pending(DesktopPreferences(dir)).isEmpty())
    }

    @Test fun lastSeenSurvivesRestart() {
        DesktopPreferences(dir).lastSeenNews = "1.6.0"
        assertEquals("1.6.0", DesktopPreferences(dir).lastSeenNews)
    }
}
