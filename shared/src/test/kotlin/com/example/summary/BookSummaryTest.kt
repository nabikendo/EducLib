package com.example.summary

import com.example.data.BackupFormat
import com.example.data.BackupMerge
import com.example.data.BackupPayload
import com.example.data.BackupSnapshot
import com.example.data.BookEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** De quem é o resumo que vale: o da pessoa, o que vem com o app ou o da internet. */
class BookSummaryTest {
    private val list = SummaryList.parse("O Rio de Joana | prado | O resumo pronto.")
    private val google = SummarySearch.SOURCE
    private fun book(summary: String? = null, source: String? = null, title: String = "O Rio de Joana", at: Long = 0) = BookEntity(
        id = 1, title = title, author = "Lia Prado", genre = "", year = 0, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1, uid = "u", updatedAt = at, summary = summary, summarySource = source
    )

    @Test fun whatThePersonWroteComesFirst() {
        assertEquals(ShownSummary("O resumo pronto.", READY_SOURCE), book().shownSummary(list))
        assertEquals(ShownSummary("O resumo pronto.", READY_SOURCE), book("Da internet.", google).shownSummary(list))
        assertEquals(ShownSummary("Meu texto.", null), book("Meu texto.").shownSummary(list))
        assertNull("tirado pela pessoa", book("").shownSummary(list))
        assertEquals(ShownSummary("Da internet.", google), book("Da internet.", google, title = "Outro").shownSummary(list)); assertNull(book(title = "Outro").shownSummary(list))
    }

    @Test fun anOldCopyOfTheBookDoesNotEraseTheSummary() {
        assertEquals("Da internet.", book().copy(genre = "Romance").withSummaryOf(book("Da internet.", google)).summary)
        assertEquals("Meu texto.", book("Da internet.", google).withSummaryOf(book("Meu texto.")).summary)
        // O título era de outro livro: o resumo achado por ele também.
        assertNull(book(title = "A Serra de Joana").withSummaryOf(book("Da internet.", google)).summary)
        assertEquals("Meu texto.", book(title = "A Serra de Joana").withSummaryOf(book("Meu texto.")).summary)
        assertEquals("Da internet.", book(title = "o rio de joana").withSummaryOf(book("Da internet.", google)).summary)
    }

    @Test fun theInternetNeverReplacesWhatSomeoneWrote() {
        assertEquals(book("Achado.", google), book().withFoundSummary(book(), "Achado."))
        assertNull(book("Meu texto.").withFoundSummary(book(), "Achado.")); assertNull(book("").withFoundSummary(book(), "Achado.")); assertNull(book(title = "Outro").withFoundSummary(book(), "Achado."))
        assertEquals(book("Novo."), book("Da internet.", google).withWrittenSummary("  Novo.\n")); assertEquals(book(""), book("Da internet.", google).withWrittenSummary("  "))
    }

    @Test fun bothDevicesEndWithTheSameSummary() {
        val none = book(); val auto = book("Da internet.", google, at = 90); val other = book("De outra edição.", google); val old = book("Velho.", at = 10); val new = book("Novo.", at = 20); val removed = book("", at = 30)
        fun check(winner: BookEntity, a: BookEntity, b: BookEntity) { assertEquals(winner.summary, mergedSummary(a, b).summary); assertEquals(winner.summary, mergedSummary(b, a).summary); assertEquals(winner.summarySource, mergedSummary(b, a).summarySource) }
        check(auto, none, auto); check(old, auto, old); check(new, old, new); check(removed, new, removed); check(removed, auto, removed); check(none, none, book(at = 5))
        assertEquals(mergedSummary(auto, other).summary, mergedSummary(other, auto).summary)
    }

    private fun snap(book: BookEntity) = BackupSnapshot(listOf(book), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    private fun merge(here: BookEntity, there: BookEntity) = BackupMerge.merge(snap(here), BackupPayload(2, 1_000, listOf(there), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()), false, now = 9_000)

    @Test fun joiningACopyKeepsTheSummary_andItIsNotAConflict() {
        val fromOldVersion = merge(book("Meu texto.", at = 10), book(at = 50).copy(genre = "Romance"))
        assertEquals("Meu texto.", fromOldVersion.snapshot.books.single().summary); assertEquals("Romance", fromOldVersion.snapshot.books.single().genre)
        val arrived = merge(book(at = 10), book("Da internet.", google, at = 10))
        assertEquals("Da internet.", arrived.snapshot.books.single().summary); assertEquals(10L, arrived.snapshot.books.single().updatedAt); assertTrue(arrived.report.conflicts.isEmpty())
    }

    @Test fun theBackupCarriesTheSummary() {
        val json = BackupFormat.toJson(snap(book("Meu texto.")))
        assertEquals("Meu texto.", BackupFormat.fromJson(json)!!.books!!.single().summary)
        assertNull(BackupFormat.fromJson(BackupFormat.toJson(snap(book())))!!.books!!.single().summary)
    }

    @Test fun aBookWithoutSummaryIsAskedOnlyOnce_andAFailureIsAskedAgain() = runBlocking {
        val asked = mutableListOf<String>(); val saved = mutableListOf<String>()
        var answer: SummaryAnswer = SummaryAnswer.Offline
        val finder = SummaryFinder({ title, author -> asked += "$title, $author"; answer }) { _, text -> saved += text; if (text == "Sem espaço.") error("disco cheio") }
        assertEquals(SummaryAnswer.Offline, finder.find(book())); assertEquals(SummaryAnswer.Offline, finder.find(book())); assertEquals(2, asked.size)
        answer = SummaryAnswer.Nothing
        finder.find(book()); assertEquals(SummaryAnswer.Nothing, finder.find(book(title = "O RIO DE JOANA"))); assertEquals(3, asked.size)
        answer = SummaryAnswer.Found("Sem espaço.")
        assertEquals(answer, finder.find(book(title = "Outro"))); assertEquals(listOf("Sem espaço."), saved); assertEquals("Outro, Lia Prado", asked.last())
    }
}
