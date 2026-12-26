package com.example.catalog

import com.example.data.BookEntity
import com.example.data.LoanEntity
import com.example.data.ShelfEntity
import com.example.data.ShelfPositionEntity
import com.example.data.dayAt
import com.example.map.describeCell
import com.example.map.locateBook
import com.example.ui.isFuzzyMatch
import com.example.ui.normalizeForSearch
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * A consulta do acervo que o aluno abre no próprio celular, pelo Wi-Fi da escola. É só leitura e só de livros: não há
 * nome de leitor, matrícula, foto nem fila em nenhuma página, porque [PublicBook] não tem onde guardar isso.
 */

/** [backOn] é o prazo mais próximo entre os exemplares emprestados. Não diz com quem eles estão. */
data class PublicBook(val title: String, val author: String, val genre: String, val place: String, val available: Int, val backOn: Long?) {
    internal val words = listOf(title, author, genre).joinToString(" ").normalizeForSearch()
}

/** O que a pessoa pediu na página. */
data class CatalogQuery(val text: String = "", val genre: String = "", val onlyAvailable: Boolean = false, val page: Int = 1) {
    /** O endereço desta busca, na página [page]. */
    fun link(page: Int): String = "/?" + listOfNotNull(
        "q=" + encode(text), "g=${encode(genre)}".takeIf { genre.isNotEmpty() }, "d=1".takeIf { onlyAvailable }, "p=$page".takeIf { page > 1 }
    ).joinToString("&")

    companion object {
        private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")

        /** Lê a parte depois do "?". O que não dá para entender é ignorado. */
        fun parse(query: String): CatalogQuery {
            val fields = query.split('&').filter { '=' in it }.associate { f ->
                f.substringBefore('=') to runCatching { URLDecoder.decode(f.substringAfter('='), "UTF-8") }.getOrDefault("").trim().take(80)
            }
            return CatalogQuery(fields["q"].orEmpty(), fields["g"].orEmpty(), fields["d"] == "1", fields["p"]?.toIntOrNull()?.coerceIn(1, 10_000) ?: 1)
        }
    }
}

class PublicCatalog(books: List<BookEntity>, loans: List<LoanEntity>, shelves: List<ShelfEntity>, positions: List<ShelfPositionEntity>) {
    /** Em ordem de título. Um livro sem nenhum exemplar (todos com baixa) não aparece. */
    val books: List<PublicBook>
    val genres: List<String>

    init {
        val due = loans.filter { it.returnDate == null }.groupBy { it.bookId }.mapValues { (_, l) -> l.minOf { it.dueDate } }
        val positionsById = positions.associateBy { it.id }
        val shelvesById = shelves.associateBy { it.id }
        this.books = books.filter { it.totalQuantity > 0 }.map { b ->
            val spot = locateBook(b, positionsById)
            val place = spot?.let { listOfNotNull(shelvesById[it.shelfId]?.name?.trim(), describeCell(it.cell).takeIf { _ -> it.cell.level != null || it.cell.column != null }).joinToString(" · ") }
            PublicBook(b.title.trim(), b.author.trim(), b.genre.trim(), place?.takeIf { it.isNotEmpty() } ?: b.location.trim(), b.availableQuantity, due[b.id].takeIf { b.availableQuantity == 0 })
        }.sortedBy { it.title.normalizeForSearch() }
        genres = this.books.map { it.genre }.filter { it.isNotEmpty() }.groupBy { it.normalizeForSearch() }.values
            .map { same -> same.groupingBy { it }.eachCount().maxBy { it.value }.key }.sortedBy { it.normalizeForSearch() }
    }

    /** Primeiro o que contém o texto como foi escrito; se não houver nada, o parecido, para um erro de digitação. */
    fun search(query: CatalogQuery): List<PublicBook> {
        val genre = query.genre.normalizeForSearch()
        val pool = books.filter { (genre.isEmpty() || it.genre.normalizeForSearch() == genre) && (!query.onlyAvailable || it.available > 0) }
        val words = query.text.normalizeForSearch().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return pool
        return pool.filter { b -> words.all { it in b.words } }
            .sortedByDescending { b -> b.title.normalizeForSearch().startsWith(words.first()) }
            .ifEmpty { pool.filter { isFuzzyMatch(query.text, it.title) || isFuzzyMatch(query.text, it.author) } }
    }
}

// ------------------------------------------------------------------ A página

private const val PER_PAGE = 40

private fun String.html() = buildString(length + 16) {
    for (c in this@html) when (c) { '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;"); '"' -> append("&quot;"); '\'' -> append("&#39;"); else -> append(c) }
}

/** A página inteira, sem script nem arquivo de fora: abre em qualquer celular e não faz o aparelho buscar nada na internet. */
fun catalogPage(catalog: PublicCatalog, query: CatalogQuery, now: Long): String {
    val found = catalog.search(query)
    val pages = ((found.size + PER_PAGE - 1) / PER_PAGE).coerceAtLeast(1)
    val page = query.page.coerceAtMost(pages)
    val date = SimpleDateFormat("dd/MM", Locale.forLanguageTag("pt-BR"))
    fun status(b: PublicBook) = when {
        b.available > 0 -> "<b class=ok>${if (b.available == 1) "1 disponível" else "${b.available} disponíveis"}</b>"
        // Com o prazo vencido não dá para prometer data.
        b.backOn != null && dayAt(b.backOn) >= dayAt(now) -> "<b class=no>Emprestado</b> · deve voltar até ${date.format(Date(b.backOn))}"
        else -> "<b class=no>Emprestado</b>"
    }
    return buildString {
        append("<!doctype html><html lang=pt-BR><head><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\"><title>Acervo da biblioteca</title><style>$STYLE</style></head><body><main>")
        append("<h1>Acervo da biblioteca</h1><form action=\"/\" method=get role=search>")
        append("<label for=q>Título, autor ou gênero</label><input id=q name=q type=search maxlength=80 value=\"${query.text.html()}\" autocomplete=off enterkeyhint=search>")
        if (catalog.genres.size > 1) {
            append("<label for=g>Gênero</label><select id=g name=g><option value=\"\">Todos</option>")
            catalog.genres.forEach { g -> append("<option${if (g.normalizeForSearch() == query.genre.normalizeForSearch()) " selected" else ""}>${g.html()}</option>") }
            append("</select>")
        }
        append("<label class=check><input type=checkbox name=d value=1${if (query.onlyAvailable) " checked" else ""}> Só os que estão na biblioteca</label><button>Buscar</button></form>")
        append("<p role=status>${when (found.size) { 0 -> "Nenhum livro encontrado. Tente só uma palavra do título."; 1 -> "1 livro"; else -> "${found.size} livros" }}</p><ul>")
        found.drop((page - 1) * PER_PAGE).take(PER_PAGE).forEach { b ->
            append("<li><h2>${b.title.html()}</h2><p>${listOf(b.author, b.genre).filter { it.isNotEmpty() }.joinToString(" · ").html()}</p><p>${status(b)}</p>")
            if (b.place.isNotEmpty()) append("<p>Onde fica: ${b.place.html()}</p>")
            append("</li>")
        }
        append("</ul>")
        if (pages > 1) {
            append("<nav aria-label=\"Páginas\">")
            if (page > 1) append("<a href=\"${query.link(page - 1).html()}\">Anterior</a>")
            append("<span>$page de $pages</span>")
            if (page < pages) append("<a href=\"${query.link(page + 1).html()}\">Próxima</a>")
            append("</nav>")
        }
        append("<footer>Para pegar ou reservar um livro, fale com a biblioteca. Esta página só abre no Wi-Fi da escola.</footer></main></body></html>")
    }
}

private const val STYLE = ":root{color-scheme:light dark;--bg:#f6f4ee;--card:#fff;--ink:#22241f;--soft:#5b5f55;--line:#8a8d82;--go:#1f5d43;--ok:#1f6b3f;--no:#9a3412}" +
    "@media(prefers-color-scheme:dark){:root{--bg:#171813;--card:#22241e;--ink:#eeece4;--soft:#b6b8ac;--line:#7d8074;--go:#8fd0ae;--ok:#8fd6a5;--no:#f3a683}button{color:#10251b!important}}" +
    "*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--ink);font:17px/1.45 system-ui,sans-serif}main{max-width:640px;margin:0 auto;padding:20px 16px 40px}" +
    "h1{font-size:26px;margin:0 0 16px}form{display:grid;gap:6px;margin-bottom:20px}label{font-size:15px;color:var(--soft)}" +
    "input[type=search],select{width:100%;min-height:48px;padding:0 12px;font:inherit;color:inherit;background:var(--card);border:1px solid var(--line);border-radius:12px;margin-bottom:6px}" +
    ".check{display:flex;align-items:center;gap:10px;min-height:44px;color:var(--ink);font-size:17px}.check input{width:22px;height:22px;accent-color:var(--go)}" +
    "button{min-height:48px;border:0;border-radius:24px;background:var(--go);color:#fff;font:600 17px system-ui,sans-serif}" +
    "ul{list-style:none;margin:0;padding:0;display:grid;gap:10px}li{background:var(--card);border-radius:14px;padding:12px 14px;overflow-wrap:anywhere}h2{font-size:18px;margin:0 0 2px}li p{margin:2px 0;color:var(--soft);font-size:15px}" +
    ".ok{color:var(--ok)}.no{color:var(--no)}nav{display:flex;justify-content:space-between;align-items:center;gap:12px;margin:18px 0}nav a{padding:12px 18px;color:var(--go);font-weight:600}" +
    "footer{margin-top:24px;font-size:14px;color:var(--soft)}:focus-visible{outline:3px solid var(--go);outline-offset:2px}"
