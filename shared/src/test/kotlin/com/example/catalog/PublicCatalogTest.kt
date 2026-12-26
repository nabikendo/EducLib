package com.example.catalog

import com.example.data.BookEntity
import com.example.data.DAY_MS
import com.example.data.LoanEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicCatalogTest {
    private val now = 1_800_000_000_000
    private fun book(id: Int, title: String, author: String = "Autor", genre: String = "Romance", free: Int = 1, total: Int = 1, position: Int? = null) = BookEntity(
        id = id, title = title, author = author, genre = genre, year = 2000, location = "Sala 2", photoPath = null, totalQuantity = total, availableQuantity = free, uid = "u$id", posicaoEstanteId = position
    )
    private fun loan(book: Int, due: Long) = LoanEntity(book, book, "Livro", "Autor", "Fulana de Tal", "Aluno - 8º A", now - 5 * DAY_MS, due)
    private val books = listOf(
        book(1, "Memórias Póstumas", "Machado de Assis", free = 0), book(2, "A Hora da Estrela", "Clarice Lispector", position = 4), book(3, "<b>Tags</b> & \"aspas\"", genre = "Informática"),
        book(4, "Atrasado", free = 0), book(5, "Todos perdidos", free = 0, total = 0)
    )
    private val catalog = PublicCatalog(
        books, listOf(loan(1, now + 3 * DAY_MS), loan(4, now - 3 * DAY_MS)), listOf(ShelfEntity(id = 2, name = "Estante Azul")), listOf(ShelfPositionEntity(id = 4, shelfId = 2, accessibilityLevel = 1, coordinate = "Zzz"))
    )
    private fun page(query: String = "") = catalogPage(catalog, CatalogQuery.parse(query), now)

    @Test fun showsAvailabilityAndPlace_neverWhoHasTheBook() {
        val html = page()
        assertFalse(html.contains("Fulana") || html.contains("8º A") || html.contains("Todos perdidos"))
        assertTrue(html.contains("Estante Azul") && html.contains("Onde fica: Sala 2") && html.contains("1 disponível"))
        assertTrue(html.contains("deve voltar até"))
        assertEquals("só o que está no prazo promete data", 1, html.split("deve voltar até").size - 1)
        assertTrue(html.contains("&lt;b&gt;Tags&lt;/b&gt; &amp; &quot;aspas&quot;") && !html.contains("<b>Tags"))
    }

    @Test fun searchIgnoresAccentsAndForgivesATypo() {
        fun titles(q: String) = catalog.search(CatalogQuery.parse(q)).map { it.title }
        assertEquals(listOf("Memórias Póstumas"), titles("q=memorias+machado"))
        assertEquals(listOf("A Hora da Estrela"), titles("q=estrlea"))
        assertEquals(listOf("<b>Tags</b> & \"aspas\""), titles("g=inform%C3%A1tica"))
        assertEquals(2, titles("d=1").size)
        assertTrue(page("q=%22%3E%3Cscript%3E").contains("value=\"&quot;&gt;&lt;script&gt;\""))
        assertTrue(page("q=nadaaqui").contains("Nenhum livro encontrado"))
        assertEquals(CatalogQuery("%zz".let { "" }, page = 1), CatalogQuery.parse("q=%zz&p=-4&x"))
    }

    @Test fun manyBooksComeInPages() {
        val big = PublicCatalog((1..95).map { book(it, "Livro %03d".format(it)) }, emptyList(), emptyList(), emptyList())
        fun at(p: Int) = catalogPage(big, CatalogQuery("livro", page = p), now)
        assertTrue(at(1).contains("Livro 040") && !at(1).contains("Livro 041") && at(1).contains("/?q=livro&amp;p=2") && !at(1).contains("Anterior"))
        assertTrue(at(3).contains("Livro 095") && !at(3).contains("Próxima"))
        assertTrue(at(99).contains("3 de 3"))
    }

    private fun get(port: Int, path: String, method: String = "GET") = (URL("http://127.0.0.1:$port$path").openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection).run {
        requestMethod = method
        responseCode to (if (responseCode < 400) inputStream else errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
    }

    @Test fun serverAnswersOnlyTheSearchPage_andManyAtOnce() {
        CatalogServer({ catalog }, preferredPort = 0, clock = { now }).use { server ->
            val (code, html) = get(server.port, "/?q=estrela")
            assertEquals(200, code); assertTrue(html.contains("A Hora da Estrela") && html.endsWith("</html>"))
            assertEquals(404, get(server.port, "/dados.json").first)
            assertEquals(405, get(server.port, "/", "DELETE").first)
            assertEquals(200 to "", get(server.port, "/", "HEAD"))
            Socket(InetAddress.getLoopbackAddress(), server.port).use { s ->
                s.getOutputStream().write("GET http://x/ FTP\r\n\r\n".toByteArray())
                assertTrue(s.getInputStream().readBytes().toString(Charsets.UTF_8).startsWith("HTTP/1.1 400"))
            }
            val pool = Executors.newFixedThreadPool(40)
            try { assertEquals(setOf(200), pool.invokeAll(List(40) { Callable { get(server.port, "/").first } }).map { it.get() }.toSet()) } finally { pool.shutdownNow() }
        }
    }

    @Test fun hostTurnsOnAndOff_andFollowsTheLibrary() {
        var data = CatalogData(books, emptyList(), emptyList(), emptyList())
        val host = CatalogHost({ data }, port = 0)
        assertNull(host.open.value)
        host.start()
        val port = host.open.value!!.port
        host.start()
        assertEquals("ligar de novo não abre outra porta", port, host.open.value!!.port)
        assertFalse(get(port, "/").second.contains("Recém-chegado"))
        data = CatalogData(books + book(9, "Recém-chegado"), emptyList(), emptyList(), emptyList())
        assertTrue(get(port, "/").second.contains("Recém-chegado"))
        host.close()
        assertNull(host.open.value)
        assertTrue(runCatching { get(port, "/") }.isFailure)
    }

    @Test fun onlyLocalAddressesAreServed_andWifiComesFirst() {
        listOf("127.0.0.1", "192.168.1.20", "10.0.0.4", "172.16.3.2", "169.254.1.1", "fe80::1", "fd12::4").forEach { assertTrue(it, CatalogServer.isLocal(InetAddress.getByName(it))) }
        listOf("8.8.8.8", "200.129.0.1", "2001:db8::1").forEach { assertFalse(it, CatalogServer.isLocal(InetAddress.getByName(it))) }
        assertEquals(listOf("wlan0", "eth0", "eth9 virtualbox host-only ethernet adapter"), listOf("eth9 virtualbox host-only ethernet adapter", "eth0", "wlan0").sortedBy(CatalogServer::rank))
    }
}
