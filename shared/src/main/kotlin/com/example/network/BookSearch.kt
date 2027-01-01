package com.example.network

import com.example.data.Isbn
import com.example.ui.normalizeForSearch
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

/** Uma edição encontrada, já com o que cada base sabia sobre ela. */
data class BookMatch(
    val title: String,
    val authors: String = "",
    val year: Int? = null,
    val pages: Int? = null,
    val publisher: String = "",
    val isbn13: String? = null,
    val subjects: String = "",
    val inPortuguese: Boolean = false,
    val covers: List<CoverOption> = emptyList(),
    val sources: Set<String> = emptySet()
)

data class CoverOption(val source: String, val url: String)

/** [reached] diz quantas bases responderam: zero resultados com zero bases é falta de internet. */
data class SearchOutcome(val matches: List<BookMatch>, val reached: Int)

/**
 * Busca de livros por ISBN, título ou autor em quatro bases abertas, todas ao mesmo tempo:
 * BrasilAPI (só ISBN), Open Library, Apple Books do Brasil e Google Books. Uma base fora do ar não
 * atrapalha as outras. Sai do aparelho só o que foi digitado na busca, nunca dado de leitor.
 */
object BookSearch {
    private const val MAX_BODY = 2L * 1024 * 1024
    internal const val APPLE = "Apple Books"
    internal const val OPEN_LIBRARY = "Open Library"
    internal const val GOOGLE = "Google Books"
    internal const val BRASIL = "BrasilAPI"
    internal const val AMAZON = "Amazon"
    internal const val GOOGLE_FEED = "https://www.google.com/books/feeds/volumes"

    internal val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .followSslRedirects(false) // nunca sair do HTTPS
        .build()

    /** As capas da Open Library passam pelo archive.org, que costuma levar uns 6 segundos. */
    internal val images: OkHttpClient = http.newBuilder().readTimeout(15, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS).build()

    private val fastest = listOf(APPLE, AMAZON, BRASIL, GOOGLE, OPEN_LIBRARY)
    private fun List<CoverOption>.fastestFirst() = distinctBy { it.url }.sortedBy { fastest.indexOf(it.source) }

    suspend fun search(query: String): SearchOutcome {
        val text = query.trim().take(120)
        if (text.length < 2) return SearchOutcome(emptyList(), 0)
        val isbn = Isbn.toIsbn13(text)
        val answers = coroutineScope {
            val calls = if (isbn != null) listOf(
                async { ask(brasilUrl(isbn), ::parseBrasilApi) },
                async { ask(openLibraryUrl("isbn:$isbn", 3)) { parseOpenLibrary(it, isbn) } },
                async { ask(url("https://itunes.apple.com/lookup", "isbn" to isbn, "country" to "br")) { parseApple(it, isbn) } },
                async { ask(googleUrl("isbn:$isbn", 3), ::parseGoogle) }
            ) else listOf(
                async { ask(openLibraryUrl(text, 15)) { parseOpenLibrary(it, null) } },
                async { ask(url("https://itunes.apple.com/search", "term" to text, "entity" to "ebook", "country" to "br", "limit" to "15")) { parseApple(it, null) } },
                async { ask(googleUrl(text, 15), ::parseGoogle) }
            )
            calls.awaitAll()
        }
        val found = answers.filterNotNull()
        val matches = if (isbn != null) listOfNotNull(mergeSameIsbn(isbn, found.flatten())) else rank(text, mergeEditions(found.flatten()))
        return SearchOutcome(matches, found.size)
    }

    /**
     * O livro de um [isbn], para listas com muitos deles. Vai primeiro à BrasilAPI, que responde depressa e tem quase tudo o que
     * se publica aqui, mas muitas vezes sem o autor nem o ano; só então às que costumam ter o resto. As buscas mais demoradas
     * ficam para quando nenhuma conhece o livro. Só vale o que está ligado ao próprio ISBN: um autor achado pelo título
     * poderia ser o de outro livro de mesmo nome.
     */
    suspend fun byIsbn(isbn: String): SearchOutcome {
        val first = ask(brasilUrl(isbn), ::parseBrasilApi)
        val match = first?.firstOrNull()
        if (match != null && match.authors.isNotBlank() && match.year != null) return SearchOutcome(listOf(match.copy(isbn13 = isbn)), 1)
        val rest = coroutineScope {
            listOf(
                async { askTwice(brasilUrl(isbn, "open-library"), ::parseBrasilApi) }, async { askTwice(googleFeedUrl(isbn)) { parseGoogleFeed(it, isbn) } }
            ).awaitAll()
        }
        val found = (listOf(first) + rest).filterNotNull()
        val merged = mergeSameIsbn(isbn, found.flatten())
        if (merged != null || found.isEmpty()) return SearchOutcome(listOfNotNull(merged), found.size)
        return SearchOutcome(search(isbn).matches, found.size)
    }

    /** Todas as capas possíveis para um livro: pelo ISBN e também pelo título com o autor. */
    suspend fun covers(isbn: String, title: String, author: String): List<CoverOption> = coroutineScope {
        val valid = Isbn.toIsbn13(isbn)
        val byIsbn = async { valid?.let { search(it).matches.flatMap(BookMatch::covers) }.orEmpty() }
        val byTitle = async {
            if (title.isBlank()) emptyList()
            else search("$title $author".trim()).matches
                .filter { sameWork(it, title, author) }
                .flatMap(BookMatch::covers)
        }
        (byIsbn.await() + valid?.let(::directCovers).orEmpty() + byTitle.await()).distinctBy { it.url }.take(14).fastestFirst()
    }

    /** Endereços montados a partir do ISBN. Podem não existir: a tela confere cada imagem antes de mostrar. */
    internal fun directCovers(isbn13: String): List<CoverOption> = listOfNotNull(
        CoverOption(OPEN_LIBRARY, "https://covers.openlibrary.org/b/isbn/$isbn13-L.jpg?default=false"),
        toIsbn10(isbn13)?.let { CoverOption(AMAZON, "https://m.media-amazon.com/images/P/$it.01._SCLZZZZZZZ_.jpg") }
    )

    internal fun toIsbn10(isbn13: String): String? {
        if (isbn13.length != 13 || !isbn13.startsWith("978")) return null
        val body = isbn13.substring(3, 12)
        val check = (11 - body.mapIndexed { i, c -> (10 - i) * (c - '0') }.sum() % 11) % 11
        return body + if (check == 10) "X" else check.toString()
    }

    // --- pedidos ---

    internal fun url(base: String, vararg query: Pair<String, String>): HttpUrl =
        base.toHttpUrl().newBuilder().apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build()

    private fun brasilUrl(isbn: String, provider: String? = null) =
        "https://brasilapi.com.br/api/isbn/v1".toHttpUrl().newBuilder().addPathSegment(isbn).apply { if (provider != null) addQueryParameter("providers", provider) }.build()

    /** O catálogo do Google no formato antigo, que não divide com o mundo todo a cota diária da API nova. */
    private fun googleFeedUrl(isbn: String) = url(GOOGLE_FEED, "q" to "isbn:$isbn", "alt" to "json")

    private fun googleUrl(q: String, max: Int) = url(
        "https://www.googleapis.com/books/v1/volumes",
        "q" to q, "country" to "BR", "langRestrict" to "pt", "printType" to "books", "maxResults" to "$max"
    )

    private fun openLibraryUrl(q: String, limit: Int) = url(
        "https://openlibrary.org/search.json",
        "q" to q, "lang" to "pt", "limit" to "$limit",
        // Sem "key" a Open Library devolve "editions" vazio, e somem o ISBN e a editora.
        "fields" to "key,title,author_name,first_publish_year,cover_i,publisher,language,number_of_pages_median,subject," +
            "editions,editions.title,editions.cover_i,editions.isbn,editions.language,editions.publisher,editions.publish_date"
    )

    /** O que uma base respondeu, ou null quando ela não respondeu. */
    internal suspend fun fetch(url: HttpUrl): String? =
        http.newCall(Request.Builder().url(url).header("Accept", "application/json").header("User-Agent", "EducLib-Android").build()).body()

    /** null quando a base não respondeu ou respondeu algo que não dá para ler. */
    private suspend fun ask(url: HttpUrl, parse: (String) -> List<BookMatch>): List<BookMatch>? = fetch(url)?.let { runCatching { parse(it) }.getOrNull() }

    /** Numa lista comprida, uma base às vezes falha por um instante; sem outra tentativa o livro ficaria sem o autor à toa. */
    private suspend fun askTwice(url: HttpUrl, parse: (String) -> List<BookMatch>): List<BookMatch>? = ask(url, parse) ?: run { delay(1_500); ask(url, parse) }

    private suspend fun Call.body(): String? = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (cont.isActive) cont.resume(null) }
            override fun onResponse(call: Call, response: Response) {
                val text = runCatching {
                    response.use { r ->
                        when {
                            r.code == 404 -> "{}" // a base respondeu: não tem o livro
                            !r.isSuccessful -> null
                            else -> r.body?.source()?.let { source ->
                                if (source.request(MAX_BODY + 1)) null else source.buffer.readUtf8()
                            }
                        }
                    }
                }.getOrNull()
                if (cont.isActive) cont.resume(text)
            }
        })
    }

    // --- leitura de cada base ---

    internal fun parseBrasilApi(json: String): List<BookMatch> {
        val o = JSONObject(json)
        val title = o.text("title").ifBlank { return emptyList() }
        return listOf(
            BookMatch(
                title = title, authors = o.optJSONArray("authors").strings().take(3).joinToString(", "),
                year = yearIn(o.text("year")), pages = o.optInt("page_count").takeIf { it > 0 },
                publisher = o.text("publisher"), isbn13 = Isbn.toIsbn13(o.text("isbn")),
                subjects = o.optJSONArray("subjects").strings().joinToString(" "), inPortuguese = true,
                covers = cover(BRASIL, o.text("cover_url")), sources = setOf(BRASIL)
            )
        )
    }

    internal fun parseOpenLibrary(json: String, isbn: String?): List<BookMatch> =
        JSONObject(json).optJSONArray("docs").objects().mapNotNull { doc ->
            // "editions" traz a edição que casou com a busca, de preferência em português.
            val edition = doc.optJSONObject("editions")?.optJSONArray("docs").objects().firstOrNull()
            val title = edition?.text("title").orEmpty().ifBlank { doc.text("title") }.ifBlank { return@mapNotNull null }
            val isbns = edition?.optJSONArray("isbn").strings().mapNotNull(Isbn::toIsbn13)
            val coverId = listOfNotNull(edition?.optLong("cover_i"), doc.optLong("cover_i")).firstOrNull { it > 0 }
            BookMatch(
                title = title,
                authors = doc.optJSONArray("author_name").strings().take(3).joinToString(", "),
                year = edition?.optJSONArray("publish_date").strings().firstNotNullOfOrNull(::yearIn)
                    ?: doc.optInt("first_publish_year").takeIf { it > 0 },
                pages = doc.optInt("number_of_pages_median").takeIf { it > 0 },
                publisher = edition?.optJSONArray("publisher").strings().firstOrNull().orEmpty(),
                isbn13 = isbn ?: isbns.firstOrNull(),
                subjects = doc.optJSONArray("subject").strings().take(20).joinToString(" "),
                inPortuguese = "por" in (edition ?: doc).optJSONArray("language").strings(),
                covers = coverId?.let { cover(OPEN_LIBRARY, "https://covers.openlibrary.org/b/id/$it-L.jpg") }.orEmpty(),
                sources = setOf(OPEN_LIBRARY)
            )
        }

    internal fun parseApple(json: String, isbn: String?): List<BookMatch> =
        JSONObject(json).optJSONArray("results").objects().mapNotNull { r ->
            val title = r.text("trackName").ifBlank { return@mapNotNull null }
            BookMatch(
                title = title, authors = r.text("artistName"), year = null, // a data é a do e-book, não a do livro
                isbn13 = isbn, subjects = r.optJSONArray("genres").strings().joinToString(" "), inPortuguese = true,
                covers = cover(APPLE, r.text("artworkUrl100").replace("/100x100bb.", "/600x900bb.")), sources = setOf(APPLE)
            )
        }

    internal fun parseGoogle(json: String): List<BookMatch> =
        JSONObject(json).optJSONArray("items").objects().mapNotNull { item ->
            val v = item.optJSONObject("volumeInfo") ?: return@mapNotNull null
            val title = v.text("title").ifBlank { return@mapNotNull null }
            val image = v.optJSONObject("imageLinks")
            BookMatch(
                title = title, authors = v.optJSONArray("authors").strings().take(3).joinToString(", "),
                year = yearIn(v.text("publishedDate")), pages = v.optInt("pageCount").takeIf { it > 0 },
                publisher = v.text("publisher"),
                isbn13 = v.optJSONArray("industryIdentifiers").objects().firstNotNullOfOrNull { Isbn.toIsbn13(it.text("identifier")) },
                subjects = v.optJSONArray("categories").strings().joinToString(" "),
                inPortuguese = v.text("language").startsWith("pt"),
                covers = cover(GOOGLE, image?.text("thumbnail").orEmpty().replace("&edge=curl", "").let { if (it.isBlank()) it else "$it&fife=w480" }),
                sources = setOf(GOOGLE)
            )
        }

    private fun cover(source: String, url: String): List<CoverOption> {
        val secure = if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url
        return if (secure.startsWith("https://")) listOf(CoverOption(source, secure)) else emptyList()
    }

    // --- juntar e ordenar ---

    /** No catálogo antigo do Google cada campo é uma lista de textos. */
    internal fun feedValues(entry: JSONObject, name: String): List<String> = entry.optJSONArray("dc$$name").objects().map { it.text("\$t") }.filter { it.isNotBlank() }
    internal fun feedEntries(json: String): List<JSONObject> = (JSONObject(json).optJSONObject("feed") ?: JSONObject()).optJSONArray("entry").objects()

    /** [isbn] confere cada resposta: a que traz só outros ISBNs é de outro livro. */
    internal fun parseGoogleFeed(json: String, isbn: String): List<BookMatch> =
        feedEntries(json).mapNotNull { e ->
            fun values(name: String) = feedValues(e, name)
            val title = values("title").joinToString(": ").ifBlank { return@mapNotNull null }
            val isbns = values("identifier").filter { it.startsWith("ISBN:") }.map { Isbn.toIsbn13(it.removePrefix("ISBN:")) }
            if (isbns.isNotEmpty() && isbn !in isbns) return@mapNotNull null
            BookMatch(
                title = title,
                // O Google distingue os xarás pela profissão: "Ricardo Carvalho (Journalist)".
                authors = values("creator").take(3).joinToString(", ") { it.substringBefore(" (").trim() }, year = values("date").firstNotNullOfOrNull(::yearIn),
                pages = values("format").firstNotNullOfOrNull { f -> Regex("(\\d+) pages").find(f)?.groupValues?.get(1)?.toIntOrNull() }?.takeIf { it > 0 },
                publisher = values("publisher").firstOrNull().orEmpty(), isbn13 = isbn, subjects = values("subject").joinToString(" "), sources = setOf(GOOGLE)
            )
        }

    private fun combine(a: BookMatch, b: BookMatch): BookMatch {
        // A Open Library usa o nome civil ("Jorge Leal Amado de Faria"); a loja usa o da capa ("Jorge Amado").
        val coverName = b.authors.takeIf { APPLE in b.sources && '&' !in it && it.isNotBlank() }
        return a.copy(
            title = if (shouting(a.title) && !shouting(b.title)) b.title else a.title,
            authors = coverName ?: a.authors.ifBlank { b.authors }, year = a.year ?: b.year, pages = a.pages ?: b.pages,
            publisher = a.publisher.ifBlank { b.publisher }, isbn13 = a.isbn13 ?: b.isbn13,
            subjects = "${a.subjects} ${b.subjects}".trim(), inPortuguese = a.inPortuguese || b.inPortuguese,
            covers = (a.covers + b.covers).fastestFirst(), sources = a.sources + b.sources
        )
    }

    private fun shouting(title: String) = title.any { it.isLetter() } && title == title.uppercase() && title.count { it.isLetter() } > 3

    /** Mesmo ISBN é a mesma edição. A ordem das bases decide quem manda em cada campo (BrasilAPI primeiro). */
    internal fun mergeSameIsbn(isbn: String, found: List<BookMatch>): BookMatch? =
        found.reduceOrNull(::combine)?.let { it.copy(isbn13 = isbn, covers = (it.covers + directCovers(isbn)).fastestFirst()) }

    private fun key(value: String) = value.normalizeForSearch().filter { it.isLetterOrDigit() || it == ' ' }.trim()

    private fun mainTitle(title: String) = key(title.substringBefore(" (").substringBefore(':').substringBefore(" - "))

    /** "O Auto da Compadecida" e "Auto da Compadecida" são a mesma obra. */
    private fun withoutArticle(title: String) = mainTitle(title).let { t -> t.substringAfter(' ', t).takeIf { t.substringBefore(' ') in ARTICLES } ?: t }
    private val ARTICLES = setOf("o", "a", "os", "as", "um", "uma", "the")

    private fun surname(author: String) = key(author.substringBefore(',')).substringAfterLast(' ')

    internal fun sameWork(match: BookMatch, title: String, author: String): Boolean =
        withoutArticle(match.title) == withoutArticle(title) &&
            (author.isBlank() || match.authors.isBlank() || surname(author) in key(match.authors).split(' '))

    /**
     * Cada edição fica numa linha. O que não diz de que edição é (a loja, sem ISBN nem ano) só empresta
     * as capas ao primeiro registro da obra: colar uma capa atual num livro de 1947 enganaria.
     */
    internal fun mergeEditions(found: List<BookMatch>): List<BookMatch> {
        val out = mutableListOf<BookMatch>()
        for (m in found) {
            val noEdition = m.isbn13 == null && m.year == null
            val at = out.indexOfFirst {
                if (noEdition) sameWork(it, m.title, m.authors) else m.isbn13 != null && it.isbn13 == m.isbn13
            }
            if (at >= 0) out[at] = combine(out[at], m) else out += m
        }
        return out
    }

    internal fun rank(query: String, found: List<BookMatch>): List<BookMatch> {
        val wanted = key(query)
        val words = wanted.split(' ').filter { it.length > 2 }
        fun score(m: BookMatch): Int {
            val title = mainTitle(m.title)
            val all = key("${m.title} ${m.authors}")
            return (if (title.isNotEmpty() && (title == wanted || wanted.startsWith("$title "))) 40 else 0) +
                (if (words.isEmpty()) 0 else 40 * words.count { it in all } / words.size) +
                (if (m.inPortuguese) 15 else 0) + (if (m.covers.isNotEmpty()) 12 else 0) +
                (if (m.isbn13 != null) 6 else 0) + 4 * m.sources.size
        }
        return found.filter { m -> words.isEmpty() || words.any { it in key("${m.title} ${m.authors}") } }
            .sortedByDescending(::score).take(20)
    }

    private fun yearIn(text: String): Int? = Regex("(1[4-9]|20)\\d\\d").find(text)?.value?.toInt()
    private fun JSONObject.text(name: String): String = if (isNull(name)) "" else optString(name).trim()
    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { optString(it).trim() }.filter { it.isNotEmpty() }
    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)
}

/**
 * Traduz os assuntos das bases, em português ou inglês, para os gêneros do EducLib. Uma obra popular traz
 * dezenas de assuntos, e um deles sempre está errado; por isso vale o gênero com mais votos. No empate,
 * vence o que vem antes na lista. null se nada casar.
 */
fun genreFromSubjects(subjects: String): String? {
    var s = subjects.normalizeForSearch()
    fun votes(vararg words: String): Int = words.sumOf { word ->
        val n = s.split(word).size - 1
        s = s.replace(word, " ") // "ficção científica" não pode contar também como "ficção"
        n
    }
    // Estes têm nome de ciência e não são o gênero Ciências.
    votes("ciencias sociais", "ciencia politica", "social science", "political science", "educacao fisica", "physical education", "metafisica", "metaphysics")
    val ranked = listOf(
        "Ficção Científica" to votes("ficcao cientifica", "science fiction", "sci-fi"),
        "Quadrinhos" to votes("historias em quadrinhos", "historia em quadrinhos", "quadrinhos", "comics", "graphic novel"),
        "Poesia" to votes("poesia", "poema", "poetry"),
        "Didáticos" to votes("didatic", "textbook", "livro escolar"),
        "Infantil" to votes("infantojuvenil", "infanto-juvenil", "infantil", "children", "contos de fadas", "fairy tales"),
        "Mistério" to votes("misterio", "policial", "mystery", "detective", "thriller", "suspense"),
        "Biografia" to votes("autobiografia", "autobiography", "biografia", "biography"),
        "Literatura Clássica" to votes("classico", "classics"),
        "Romance" to votes("romance", "novela", "ficcao", "fiction", "novel"),
        "História" to votes("historia", "history"),
        "Ciências" to votes("ciencia", "science", "biologia", "biology", "fisica", "physics", "quimica", "chemistry", "matematica", "mathematics", "astronomia", "astronomy")
    )
    val best = ranked.maxOf { it.second }
    return if (best == 0) null else ranked.first { it.second == best }.first
}

/** Pixel transparente, faixa de "imagem indisponível" e miniaturas não servem de capa. */
fun looksLikeCover(width: Int, height: Int): Boolean = width >= 120 && height >= 160 && height.toFloat() / width in 1.05f..2.2f
