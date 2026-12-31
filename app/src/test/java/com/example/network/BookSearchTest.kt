package com.example.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BookSearchTest {
    @Test fun openLibrary_prefersTheMatchingEdition() {
        val m = BookSearch.parseOpenLibrary(
            """{"docs":[{"title":"Nineteen Eighty-Four","author_name":["George Orwell"],"cover_i":1,"first_publish_year":1949,"language":["eng","por"],
               "editions":{"docs":[{"title":"1984","cover_i":77,"isbn":["8535914846"],"language":["por"],"publisher":["Companhia das Letras"],"publish_date":["Jul 2009"]}]}}]}""", null
        ).single()
        assertEquals("1984", m.title)
        assertEquals(2009, m.year)
        assertEquals("9788535914849", m.isbn13)
        assertEquals("https://covers.openlibrary.org/b/id/77-L.jpg", m.covers.single().url)
        assertTrue(m.inPortuguese)
    }

    @Test fun nullsAndMissingFields_areNotTheWordNull() {
        val m = BookSearch.parseBrasilApi("""{"title":"Iracema","authors":null,"publisher":null,"year":null,"cover_url":null}""").single()
        assertEquals("", m.publisher)
        assertNull(m.year)
        assertTrue(m.covers.isEmpty())
        assertTrue(BookSearch.parseGoogle("{}").isEmpty())
    }

    @Test fun apple_usesALargeCoverAndIgnoresTheEbookDate() {
        val m = BookSearch.parseApple(
            """{"results":[{"trackName":"Capitães da Areia","artistName":"Jorge Amado","releaseDate":"2008-03-10","artworkUrl100":"https://is1-ssl.mzstatic.com/a/100x100bb.jpg"}]}""", null
        ).single()
        assertEquals("https://is1-ssl.mzstatic.com/a/600x900bb.jpg", m.covers.single().url)
        assertNull(m.year)
    }

    @Test fun coversAreAlwaysHttps() {
        val m = BookSearch.parseGoogle(
            """{"items":[{"volumeInfo":{"title":"X","imageLinks":{"thumbnail":"http://books.google.com/c?id=1&edge=curl"}}}]}"""
        ).single()
        assertEquals("https://books.google.com/c?id=1&fife=w480", m.covers.single().url)
        assertTrue(BookSearch.parseBrasilApi("""{"title":"X","cover_url":"file:///data/x"}""").single().covers.isEmpty())
    }

    @Test fun sameWorkFromTwoBases_becomesOne_butTwoIsbnsStayApart() {
        val ol = BookMatch("Capitães da areia", "Jorge Amado", isbn13 = "9788535914061", sources = setOf("a"))
        val apple = BookMatch("Capitães da Areia", "Jorge Amado", covers = listOf(CoverOption("b", "https://b")), sources = setOf("b"))
        val other = BookMatch("Capitães da Areia", "Jorge Amado", isbn13 = "9788501005304", sources = setOf("c"))
        val merged = BookSearch.mergeEditions(listOf(ol, apple, other))
        assertEquals(2, merged.size)
        assertEquals("https://b", merged[0].covers.single().url)
    }

    @Test fun editionsOfTheSameWork_stayApart_andShoutingTitlesAreReplaced() {
        val old = BookMatch("Vidas Secas", "Graciliano Ramos", year = 1947, sources = setOf("a"))
        val new = old.copy(year = 2003, isbn13 = "9788501067340")
        val store = BookMatch("Vidas Secas", "Graciliano Ramos", covers = listOf(CoverOption(BookSearch.APPLE, "https://c")), sources = setOf(BookSearch.APPLE))
        val merged = BookSearch.mergeEditions(listOf(new, old, store))
        assertEquals(listOf(1, 0), merged.map { it.covers.size })
        val one = BookSearch.mergeSameIsbn("9788501005304", listOf(BookMatch("CAPITAES DE AREIA"), BookMatch("Capitães da Areia", "Jorge Amado")))!!
        assertEquals("Capitães da Areia", one.title)
    }

    @Test fun ranking_putsTheBookBeforeStudyGuidesAboutIt() {
        val ranked = BookSearch.rank("capitaes da areia", listOf(
            BookMatch("Sobre o Romance Social: Ideologia em Capitães da Areia", "Leandro Ribeiro", inPortuguese = true, covers = listOf(CoverOption("a", "https://a"))),
            BookMatch("Capitães da Areia", "Jorge Amado", inPortuguese = true),
            BookMatch("Culinária fácil", "Fulano")
        ))
        assertEquals("Jorge Amado", ranked.first().authors)
        assertEquals(2, ranked.size)
    }

    @Test fun isbn10ForAmazon() {
        assertEquals("8535914846", BookSearch.toIsbn10("9788535914849"))
        assertNull(BookSearch.toIsbn10("9791234567896"))
    }

    @Test fun genres() {
        assertEquals("Ficção Científica", genreFromSubjects("Science Fiction & Fantasy"))
        assertEquals("Romance", genreFromSubjects("Ficção brasileira"))
        assertNull(genreFromSubjects("Culinária"))
        // Caso real de Vidas Secas: uma única edição marcada errado não pode decidir.
        assertEquals("Literatura Clássica", genreFromSubjects("Ficção e literatura Livros Clássicos Clássicos Livros Ficção e literatura Clássicos Ficção científica e fantasia"))
    }

    // Resposta de verdade do catálogo do Google no formato antigo, sem a descrição.
    private val feed = """{"feed":{"entry":[{"dc${'$'}creator":[{"${'$'}t":"Mary França"},{"${'$'}t":"Eliardo França"}],"dc${'$'}date":[{"${'$'}t":"2007"}],"dc${'$'}format":[{"${'$'}t":"30 pages"},{"${'$'}t":"book"}],
        "dc${'$'}identifier":[{"${'$'}t":"zIFYNQAACAAJ"},{"${'$'}t":"ISBN:852601207X"},{"${'$'}t":"ISBN:9788526012073"}],"dc${'$'}subject":[{"${'$'}t":"Animals"}],
        "dc${'$'}title":[{"${'$'}t":"O macaco faz das suas"},{"${'$'}t":"um passeio pelo folclore"}]}]}}"""

    @Test fun theGoogleFeed_givesTheAuthorOfThatIsbnOnly() {
        val m = BookSearch.parseGoogleFeed(feed, "9788526012073").single()
        assertEquals(listOf("O macaco faz das suas: um passeio pelo folclore", "Mary França, Eliardo França", 2007, 30, "9788526012073"), listOf(m.title, m.authors, m.year, m.pages, m.isbn13))
        assertTrue("o ISBN de outro livro não serve", BookSearch.parseGoogleFeed(feed, "9788535914849").isEmpty())
        assertTrue(BookSearch.parseGoogleFeed("""{"feed":{}}""", "9788535914849").isEmpty())
        val job = """{"feed":{"entry":[{"dc${'$'}creator":[{"${'$'}t":"Ricardo Carvalho (Journalist)"}],"dc${'$'}title":[{"${'$'}t":"O cardeal"}]}]}}"""
        assertEquals("Ricardo Carvalho", BookSearch.parseGoogleFeed(job, "9788526012219").single().authors)
    }
}
