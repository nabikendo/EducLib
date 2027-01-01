package com.example.summary

import com.example.data.isAuthorName
import com.example.network.BookSearch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.HttpUrl
import org.json.JSONObject

/** O que a busca do resumo de um livro trouxe. [Offline] é o catálogo que não respondeu, e vale tentar de novo. */
sealed interface SummaryAnswer {
    data class Found(val text: String) : SummaryAnswer
    data object Nothing : SummaryAnswer
    data object Offline : SummaryAnswer
}

/**
 * Procura no catálogo do Google o resumo de um livro que não está na [SummaryList]. Saem do aparelho só o título e o autor.
 * Sem autor não procura: um livro de mesmo nome traria o resumo errado.
 */
object SummarySearch {
    const val SOURCE = "Google Livros"
    private const val EDITIONS = 4

    suspend fun find(title: String, author: String): SummaryAnswer = find(title, author, BookSearch::fetch)

    internal suspend fun find(title: String, author: String, fetch: suspend (HttpUrl) -> String?): SummaryAnswer {
        if (!isAuthorName(author) || titleKey(title).isEmpty()) return SummaryAnswer.Nothing
        val answer = fetch(searchUrl(title, author)) ?: return SummaryAnswer.Offline
        val editions = read { BookSearch.feedEntries(answer) }.orEmpty().map(::Edition).filter { it.hasText && it.isOf(title, author) }.take(EDITIONS)
        // Na lista a descrição vem cortada; a inteira está na página de cada edição.
        val texts = coroutineScope { editions.map { e -> async { fetch(volumeUrl(e.id))?.let { read { wholeText(it) } } ?: e.text } }.awaitAll() }
        val best = texts.mapIndexedNotNull { i, text -> SummaryPicker.pick(text, title, author)?.let { it.copy(score = it.score - i * 0.1) } }.maxByOrNull { it.score }
        return if (best != null && best.score >= SummaryPicker.GOOD) SummaryAnswer.Found(best.text) else SummaryAnswer.Nothing
    }

    private inline fun <T> read(parse: () -> T): T? = runCatching(parse).getOrNull()

    internal fun searchUrl(title: String, author: String): HttpUrl {
        val writer = author.split(',', ';').first().substringBefore(" e ").substringBefore(" & ").trim()
        // "lr" deixa só o que está em português; sem ele as edições estrangeiras tomam a lista toda.
        return BookSearch.url(BookSearch.GOOGLE_FEED, "q" to "intitle:\"${titleParts(title).first()}\" inauthor:\"$writer\"".replace('\n', ' '), "alt" to "json", "lr" to "pt", "max-results" to "20")
    }

    internal fun volumeUrl(id: String): HttpUrl = BookSearch.url(BookSearch.GOOGLE_FEED, "alt" to "json").newBuilder().addPathSegment(id).build()

    private fun wholeText(json: String): String? = JSONObject(json).optJSONObject("entry")?.let { BookSearch.feedValues(it, "description").joinToString(" ") }?.ifBlank { null }

    private class Edition(entry: JSONObject) {
        val id = entry.optJSONObject("id")?.optString("\$t").orEmpty().substringAfterLast('/')
        val text = BookSearch.feedValues(entry, "description").joinToString(" ")
        private val title = BookSearch.feedValues(entry, "title").joinToString(": ")
        private val authors = BookSearch.feedValues(entry, "creator").flatMap(::words)
        val hasText get() = id.isNotEmpty() && text.length >= 50

        fun isOf(wanted: String, author: String) = sameTitle(wanted, title) && (authors.isEmpty() || words(author.split(',', ';').first()).last() in authors)
    }

    /** Numa série, o subtítulo diz qual é o livro: se os dois têm um e eles não batem, são livros diferentes. */
    internal fun sameTitle(a: String, b: String): Boolean {
        val (one, other) = listOf(a, b).map { t -> titleParts(t).map(::titleKey).filter { it.isNotEmpty() } }
        if (one.isEmpty() || other.isEmpty()) return false
        return one.joinToString(" ") == other.joinToString(" ") || titleKey(a) == titleKey(b) || (one.size == 1 && one[0] == other[0]) || (other.size == 1 && other[0] in one)
    }
}
