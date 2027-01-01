package com.example.summary

import com.example.data.BookEntity
import kotlinx.coroutines.CancellationException

/** O resumo que a ficha mostra. Sem [source], foi escrito na biblioteca. */
data class ShownSummary(val text: String, val source: String?)

/** A origem dos resumos da [SummaryList]. */
const val READY_SOURCE = "Resumo do EducLib"

private val BookEntity.automaticSummary get() = summarySource != null

/** A pessoa escreveu o resumo, ou tirou o que havia: o app não mexe mais nele. */
val BookEntity.ownSummary: Boolean get() = summary != null && !automaticSummary

/** O que a pessoa escreveu vale mais; depois o da lista que vem com o app; por fim o que a internet trouxe. */
fun BookEntity.shownSummary(list: SummaryList): ShownSummary? = when {
    ownSummary -> summary?.takeIf { it.isNotBlank() }?.let { ShownSummary(it, null) }
    else -> list.find(title, author)?.let { ShownSummary(it, READY_SOURCE) } ?: summary?.takeIf { it.isNotBlank() }?.let { ShownSummary(it, summarySource) }
}

private fun BookEntity.isSameWorkAs(other: BookEntity) = titleKey(title) == titleKey(other.title) && words(author) == words(other.author)

/**
 * Este livro com o resumo de [stored], o que está gravado agora: a ficha de edição guarda uma cópia de quando abriu, e o resumo pode ter
 * chegado depois. Se ela trocou o título ou o autor, o da internet era de outro livro, e sai para ser procurado de novo.
 */
fun BookEntity.withSummaryOf(stored: BookEntity): BookEntity =
    if (stored.automaticSummary && !isSameWorkAs(stored)) copy(summary = null, summarySource = null) else copy(summary = stored.summary, summarySource = stored.summarySource)

/** Este livro com o resumo que a busca por [searched] achou, ou null se enquanto isso ele virou outro livro ou ganhou um escrito por alguém. */
fun BookEntity.withFoundSummary(searched: BookEntity, text: String): BookEntity? =
    if (ownSummary || !isSameWorkAs(searched)) null else copy(summary = text, summarySource = SummarySearch.SOURCE)

/** O resumo escrito por uma pessoa; em branco, ela tirou o que havia. */
fun BookEntity.withWrittenSummary(text: String): BookEntity = copy(summary = text.trim().take(MAX_SUMMARY), summarySource = null)

const val MAX_SUMMARY = 1000

/**
 * De que lado fica o resumo ao juntar duas cópias do mesmo livro. Um texto nunca se perde para uma cópia sem ele, e o de uma pessoa vale mais
 * que o automático; entre duas pessoas, o da edição mais nova. Os dois aparelhos chegam ao mesmo, qualquer que seja o que junta.
 */
internal fun mergedSummary(a: BookEntity, b: BookEntity): BookEntity = maxOf(
    a, b, compareBy<BookEntity> { it.summary != null }.thenBy { it.ownSummary }.thenBy { if (it.ownSummary) it.updatedAt else 0L }.thenBy { it.summary }
)

/** As buscas feitas pela ficha. Um livro sem resumo no catálogo só é procurado de novo quando o app é aberto outra vez. */
class SummaryFinder(private val lookUp: suspend (String, String) -> SummaryAnswer = { title, author -> SummarySearch.find(title, author) }, private val save: suspend (BookEntity, String) -> Unit) {
    private val withNothing = HashSet<String>()

    suspend fun find(book: BookEntity): SummaryAnswer {
        val key = titleKey(book.title) + "|" + words(book.author).joinToString(" ")
        if (key in withNothing) return SummaryAnswer.Nothing
        val answer = lookUp(book.title, book.author)
        when (answer) {
            // Sem espaço para gravar, o texto ainda aparece desta vez.
            is SummaryAnswer.Found -> try { save(book, answer.text) } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            SummaryAnswer.Nothing -> withNothing += key
            SummaryAnswer.Offline -> Unit
        }
        return answer
    }
}
