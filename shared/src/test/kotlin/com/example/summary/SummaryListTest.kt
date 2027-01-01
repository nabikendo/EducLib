package com.example.summary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Os resumos que vêm com o app: o arquivo inteiro e o jeito de achar o livro nele. */
class SummaryListTest {
    private val lines = SummaryList::class.java.getResourceAsStream(SummaryList.FILE)!!.use { it.readBytes().decodeToString() }.lines().filter { it.isNotBlank() && !it.startsWith("#") }
    private val list = SummaryList.ready

    @Test fun everyLineOfTheFileIsReadable() {
        assertTrue("só ${lines.size} livros", lines.size > 700)
        for (line in lines) {
            val fields = line.split(" | ")
            assertEquals(line, 3, fields.size)
            val (titles, authors, text) = fields
            assertTrue(line, titles.split(" / ").all { titleKey(it).isNotEmpty() })
            assertTrue(line, authors == "*" || authors.split(", ").all { Regex("[a-z]{2,}\\*?").matches(it) })
            assertTrue("${text.length}: $line", text.length in 60..230 && text.last() in ".!?" && text.first().isLetterOrDigit() && "  " !in text)
        }
    }

    @Test fun noBookIsThereTwice() {
        val seen = HashMap<String, MutableList<String>>()
        for (line in lines) {
            val (titles, authors) = line.split(" | ")
            titles.split(" / ").map(::titleKey).distinct().forEach { key -> authors.split(", ").forEach { seen.getOrPut(key) { mutableListOf() } += it } }
        }
        val repeated = seen.filterValues { it.size != it.distinct().size }
        assertTrue("repetidos: $repeated", repeated.isEmpty())
    }

    @Test fun eachTitleFindsItsOwnSummary() {
        for (line in lines) {
            val (titles, authors, text) = line.split(" | ")
            val author = authors.split(", ").first().trimEnd('*').ifEmpty { "Qualquer Pessoa" }
            titles.split(" / ").forEach { title -> assertEquals(title, text, list.find(title, "Nome $author")) }
        }
    }

    @Test fun theSameBookIsFoundHoweverTheCatalogueWritesIt() {
        val right = list.find("O Cortiço", "Aluísio Azevedo")
        assertNotNull(right)
        for (title in listOf("o cortico", "Cortiço, O", "O CORTIÇO", "O Cortiço (edição de bolso)", "O Cortiço: texto integral", "O cortiço - edição comentada", "O Cortiço [Clássicos]"))
            assertEquals(title, right, list.find(title, "AZEVEDO, Aluísio"))
        assertEquals(list.find("Olhos d'Água", "Conceição Evaristo"), list.find("Olhos d’agua", "Evaristo, Conceição"))
    }

    @Test fun inASeriesTheSubtitleTellsWhichBookItIs() {
        val ring = list.find("A Sociedade do Anel", "J. R. R. Tolkien")
        assertNotNull(ring)
        assertEquals(ring, list.find("O Senhor dos Anéis: A Sociedade do Anel", "J. R. R. Tolkien"))
        assertEquals(ring, list.find("A Sociedade do Anel - Vol. 1", "J.R.R. Tolkien"))
        val thief = list.find("O Ladrão de Raios", "Rick Riordan")
        assertNotNull(thief); assertEquals(thief, list.find("Percy Jackson e os Olimpianos: O Ladrão de Raios", "Rick Riordan"))
        assertNotEquals(ring, list.find("O Senhor dos Anéis: As Duas Torres", "J. R. R. Tolkien"))
    }

    @Test fun aCommonTitleByAnotherAuthorIsAnotherBook() {
        assertNotNull(list.find("Helena", "Machado de Assis"))
        assertNull(list.find("Helena", "Outra Pessoa"))
        assertNotEquals(list.find("Ressurreição", "Machado de Assis"), list.find("Ressurreição", "Liev Tolstói"))
        assertNull(list.find("Livro que ninguém escreveu", "Ninguém"))
        assertNull(list.find("", "")); assertNull(list.find("...", "Machado de Assis"))
    }

    @Test fun theSchoolAdaptationsShareTheSummaryOfTheWork() {
        val quixote = list.find("Dom Quixote", "Miguel de Cervantes")
        assertNotNull(quixote); assertEquals(quixote, list.find("Dom Quixote", "Ferreira Gullar"))
    }

    @Test fun withoutTheAuthorOnlyATitleThatIsNotCommonCounts() {
        assertNull(list.find("Helena", "Autor não informado"))
        assertEquals(list.find("Torto Arado", "Itamar Vieira Junior"), list.find("Torto Arado", "Autor não informado"))
        assertEquals(list.find("A Menina que Roubava Livros", "Markus Zusak"), list.find("A menina que roubava livros", "Vários autores"))
    }

    @Test fun theFormatIgnoresWhatIsNotABook() {
        val small = SummaryList.parse("# comentário | a | b\n\nA Casa / Casa Verde | silva, souz* | Uma casa.\nsem campos\nA Casa | prado | Outra casa.\n")
        assertEquals("Uma casa.", small.find("Casa Verde", "Ana Souza")); assertEquals("Uma casa.", small.find("a casa", "João da Silva")); assertEquals("Outra casa.", small.find("A casa", "Prado"))
        assertNull(small.find("A casa", "Lima")); assertEquals(setOf("casa", "casa verde"), small.titles)
    }
}
