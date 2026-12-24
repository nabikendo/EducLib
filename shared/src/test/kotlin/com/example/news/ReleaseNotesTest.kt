package com.example.news

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesTest {
    private val sample = """
        # Novidades do EducLib

        <!--
        ## 99.0.0
        Instruções para quem escreve; nunca aparecem.
        -->

        ## 17.2.0

        **Novidades ao atualizar**
        Depois de cada atualização,
        o app mostra o que mudou.

        - **Relatórios:** por turma.
        - Veja a [release](https://example.com).

        ### Computador 1.7.0

        **No computador**
        Também mostra.

        ## 17.1.1

        Correções internas.

        ## 17.1.0

        **Importar**
        Junta os dados.

        ### Computador 1.6.0

        Junta cópias.
    """.trimIndent()

    private val releases = ReleaseNotes.parse(sample)

    @Test
    fun readsEachVersionAndTheDesktopPart() {
        assertEquals(listOf("17.2.0", "17.1.1", "17.1.0"), releases.map { it.version })
        val first = releases.first()
        assertEquals(
            listOf(
                NoteBlock.Heading("Novidades ao atualizar"),
                NoteBlock.Paragraph("Depois de cada atualização, o app mostra o que mudou."),
                NoteBlock.Item("**Relatórios:** por turma."),
                NoteBlock.Item("Veja a [release](https://example.com)."),
            ),
            first.blocks
        )
        assertEquals("1.7.0", first.desktopVersion)
        assertEquals(listOf(NoteBlock.Heading("No computador"), NoteBlock.Paragraph("Também mostra.")), first.desktopBlocks)
        assertNull(releases[1].desktopVersion)
    }

    @Test
    fun commentsAreNeverShown() {
        assertTrue(releases.none { it.version == "99.0.0" })
    }

    @Test
    fun freshInstallShowsNothing() {
        assertTrue(ReleaseNotes.toShow(releases, NotesPlatform.ANDROID, null, "17.2.0", freshInstall = true).isEmpty())
    }

    @Test
    fun updateFromAVersionWithoutTheFeatureShowsOnlyTheCurrentVersion() {
        val shown = ReleaseNotes.toShow(releases, NotesPlatform.ANDROID, null, "17.2.0", freshInstall = false)
        assertEquals(listOf("17.2.0"), shown.map { it.version })
    }

    @Test
    fun skippedVersionsAreShownNewestFirst() {
        val shown = ReleaseNotes.toShow(releases, NotesPlatform.ANDROID, "17.0.0", "17.2.0", freshInstall = false)
        assertEquals(listOf("17.2.0", "17.1.1", "17.1.0"), shown.map { it.version })
    }

    @Test
    fun onlyVersionsAfterTheLastSeenOne() {
        val shown = ReleaseNotes.toShow(releases, NotesPlatform.ANDROID, "17.1.0", "17.2.0", freshInstall = false)
        assertEquals(listOf("17.2.0", "17.1.1"), shown.map { it.version })
    }

    @Test
    fun sameOrOlderVersionShowsNothing() {
        assertTrue(ReleaseNotes.toShow(releases, NotesPlatform.ANDROID, "17.2.0", "17.2.0", freshInstall = false).isEmpty())
        assertTrue(ReleaseNotes.toShow(releases, NotesPlatform.ANDROID, "17.2.0", "17.1.1", freshInstall = false).isEmpty())
    }

    @Test
    fun neverMoreThanTheLimit() {
        val many = (1..6).map { NotesRelease("1.$it.0", listOf(NoteBlock.Paragraph("v$it"))) }
        val shown = ReleaseNotes.toShow(many, NotesPlatform.ANDROID, "1.0.0", "1.6.0", freshInstall = false)
        assertEquals(listOf("1.6.0", "1.5.0", "1.4.0"), shown.map { it.version })
    }

    @Test
    fun desktopUsesItsOwnVersions() {
        val shown = ReleaseNotes.toShow(releases, NotesPlatform.DESKTOP, "1.5.0", "1.7.0", freshInstall = false)
        assertEquals(listOf("1.7.0", "1.6.0"), shown.map { it.version })
        assertEquals(listOf(NoteBlock.Paragraph("Junta cópias.")), shown[1].blocks)
    }

    @Test
    fun versionWithoutNotesShowsNothing() {
        assertTrue(ReleaseNotes.toShow(releases, NotesPlatform.ANDROID, "17.2.0", "17.3.0", freshInstall = false).isEmpty())
    }

    @Test
    fun comparesNumerically() {
        assertEquals(1, ReleaseNotes.compareVersions("17.10.0", "17.9.9"))
        assertEquals(0, ReleaseNotes.compareVersions("v17.2", "17.2.0"))
        assertEquals(-1, ReleaseNotes.compareVersions("1.6.0", "1.7.0"))
        assertNull(ReleaseNotes.compareVersions("abc", "1.0.0"))
    }

    @Test
    fun spansKeepBoldAndDropLinks() {
        assertEquals(
            listOf(NoteSpan("Relatórios:", true), NoteSpan(" por turma.", false)),
            noteSpans("**Relatórios:** por turma.")
        )
        assertEquals("Veja a release e o SHA256SUMS.txt.", notePlainText("Veja a [release](https://x.y) e o `SHA256SUMS.txt`."))
    }

    /** O arquivo de verdade, o mesmo que vai dentro dos apps e vira o texto da release. */
    @Test
    fun bundledFileIsValid() {
        val file = File("../novidades/NOVIDADES.md")
        assertTrue("Arquivo de novidades não encontrado em ${file.absolutePath}", file.isFile)
        val all = ReleaseNotes.parse(file.readText())
        assertTrue(all.isNotEmpty())
        assertEquals("Versões repetidas no arquivo de novidades", all.size, all.map { it.version }.toSet().size)
        val ordered = all.sortedWith { a, b -> ReleaseNotes.compareVersions(b.version, a.version)!! }
        assertEquals("A versão mais nova deve vir primeiro", ordered.map { it.version }, all.map { it.version })
        all.forEach { release ->
            assertTrue("A versão ${release.version} não tem texto", release.blocks.isNotEmpty())
            if (release.desktopVersion != null) {
                assertTrue("Computador ${release.desktopVersion} sem texto", release.desktopBlocks.isNotEmpty())
            }
        }
    }
}
