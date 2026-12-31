package com.example.network

import com.example.data.BookEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MissingCoversTest {
    private fun book(id: Int = 1, isbn: String = "", title: String = "Dom Casmurro", author: String = "Machado de Assis") =
        BookEntity(id = id, title = title, author = author, isbn = isbn, genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 1, availableQuantity = 1)
    private fun match(title: String, author: String, url: String) = BookMatch(title = title, authors = author, covers = listOf(CoverOption("Teste", url)))

    @Test fun withIsbn_theDirectAddressComesBeforeAnySearch() = runBlocking {
        val asked = mutableListOf<String>()
        val found = findCover(book(isbn = "978-85-359-1484-9"), search = { error("não precisava procurar") }) { url -> asked += url; "foto" }
        assertEquals("foto", found.cover); assertEquals(1, asked.size)
    }

    @Test fun withoutIsbn_onlyTheSameWorkBySameAuthorCounts() = runBlocking {
        val outcome = SearchOutcome(listOf(match("Dom Casmurro em quadrinhos", "Outra Pessoa", "https://x/errada"), match("Dom Casmurro", "Machado de Assis", "https://x/certa")), reached = 2)
        val asked = mutableListOf<String>()
        val found = findCover(book(), search = { outcome }) { url -> asked += url; url }
        assertEquals("https://x/certa", found.cover); assertEquals(listOf("https://x/certa"), asked)
    }

    @Test fun theLeadingArticleDoesNotMakeAnotherWork() {
        assertTrue(BookSearch.sameWork(BookMatch("Auto da Compadecida", "Ariano Suassuna"), "O Auto da Compadecida", "Ariano Suassuna"))
        assertFalse(BookSearch.sameWork(BookMatch("A", "Ana"), "O", "Ana"))
        assertFalse(BookSearch.sameWork(BookMatch("A Moreninha", "Macedo"), "A Moça", "Macedo"))
    }

    @Test fun noOneAddressIsAskedTwice_andSilenceIsNotTheSameAsNotFound() = runBlocking {
        val asked = mutableListOf<String>()
        val same = SearchOutcome(listOf(match("Dom Casmurro", "Machado de Assis", "https://x/1")), reached = 1)
        val none = findCover<String>(book(isbn = "9788535914849"), search = { same }) { url -> asked += url; null }
        assertNull(none.cover); assertEquals(1, none.bases); assertEquals(asked.distinct(), asked); assertTrue("https://x/1" in asked)
        assertEquals(0, findCover<String>(book(), search = { SearchOutcome(emptyList(), reached = 0) }) { null }.bases)
    }

    /** Roda a busca até o fim e devolve como ela terminou. */
    private fun fill(books: List<BookEntity>, during: (BulkSearch<BookEntity>, BookEntity) -> Unit = { _, _ -> }, result: (BookEntity) -> BulkResult): Pair<BulkRun, List<Int>> = runBlocking {
        val seen = mutableListOf<Int>()
        val job = Job(coroutineContext[Job])
        lateinit var filler: BulkSearch<BookEntity>
        filler = BulkSearch<BookEntity>(CoroutineScope(coroutineContext + job), { it.id }, restMs = 1) { b -> seen += b.id; during(filler, b); yield(); result(b) }
        filler.start(books)
        while (filler.run.value?.end == null) yield()
        job.cancel()
        filler.run.value!! to seen
    }

    @Test fun countsWhatItFound_andTakesNewBooksMidway() {
        val (run, seen) = fill((1..10).map { book(it) }, during = { f, b -> if (b.id == 10) f.start(listOf(book(10), book(11), book(12))) }) { if (it.id % 2 == 0) BulkResult.Saved else BulkResult.NotFound(2) }
        assertEquals(BulkRun(12, 12, 6, BulkEnd.DONE), run); assertEquals((1..12).toList(), seen.sorted())
    }

    @Test fun givesUpWithoutInternet_butNotOnALoneFailure() {
        val (offline, tried) = fill((1..200).map { book(it) }) { BulkResult.NotFound(0) }
        assertEquals(BulkEnd.NO_ANSWER, offline.end); assertTrue("tentou ${tried.size}", tried.size < 10); assertEquals(tried.size, offline.done)
        assertEquals(BulkEnd.DONE, fill((1..30).map { book(it) }) { if (it.id % 3 == 0) BulkResult.NotFound(0) else BulkResult.NotFound(2) }.first.end)
    }

    @Test fun aBaseThatFellSilent_isWaitedFor_andItsBooksAreAskedAgain() {
        // Depois de 10 pedidos uma das duas bases se cala; ela volta quando a busca descansa.
        var asked = 0; var rests = 0
        val times = mutableMapOf<Int, Int>()
        val (run, _) = fill((1..40).map { book(it) }, during = { f, _ -> if (f.run.value!!.resting) error("não pede nada enquanto descansa") }) { b ->
            times.merge(b.id, 1, Int::plus)
            asked++
            if (b.id % 5 == 0) BulkResult.NotFound(if (asked % 14 < 10) 2 else 1) else if (asked % 14 < 10) BulkResult.Saved else BulkResult.NotFound(1).also { rests++ }
        }
        assertEquals(BulkRun(40, 40, 32, BulkEnd.DONE), run); assertTrue(rests > 0 && times.values.any { it > 1 })
    }

    @Test fun aBaseThatNeverComesBack_doesNotHoldTheSearch() {
        var asked = 0
        val (run, seen) = fill((1..60).map { book(it) }) { BulkResult.NotFound(if (++asked < 5) 3 else 1) }
        assertEquals(BulkRun(60, 60, 0, BulkEnd.DONE), run); assertTrue("pediu ${seen.size} vezes", seen.size < 75)
    }

    @Test fun aFullDiskStopsEverything() {
        val (run, tried) = fill((1..200).map { book(it) }) { if (it.id == 5) throw java.io.IOException("sem espaço") else BulkResult.Saved }
        assertEquals(BulkEnd.NOT_SAVED, run.end); assertTrue(tried.size < 12); assertTrue(run.saved >= 4)
    }

    @Test fun stopsWhenAsked_andStartsAgain() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val filler = BulkSearch<BookEntity>(this, { it.id }) { calls++; gate.await(); BulkResult.Saved }
        filler.start((1..9).map { book(it) }); yield()
        assertNull(filler.run.value!!.end)
        filler.dismiss(); assertEquals("não some enquanto corre", 9, filler.run.value!!.total)
        filler.stop()
        assertEquals(BulkEnd.STOPPED, filler.run.value!!.end)
        gate.complete(Unit)
        filler.start((1..9).map { book(it) })
        while (filler.run.value?.end == null) yield()
        assertEquals(BulkRun(9, 9, 9, BulkEnd.DONE), filler.run.value)
        filler.dismiss(); assertNull(filler.run.value)
    }
}
