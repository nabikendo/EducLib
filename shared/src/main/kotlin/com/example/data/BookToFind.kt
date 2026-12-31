package com.example.data

import com.example.network.BookMatch
import com.example.network.genreFromSubjects
import com.example.ui.normalizeForSearch
import org.json.JSONArray
import org.json.JSONObject

/** Um livro da planilha que veio só com o ISBN, ou sem o título ou o autor: o resto vem das bases de livros. */
data class BookToFind(
    val isbn: String, val title: String = "", val author: String = "", val genre: String = "", val year: Int? = null,
    val location: String = "", val copies: Int = 1
) {
    /** O livro pronto para o acervo. O que a planilha diz vale mais que [match]. null se ninguém sabe o título. */
    fun toBook(match: BookMatch?): BookEntity? {
        val name = title.ifBlank { match?.title.orEmpty() }.replace(SPACES, " ").trim().ifEmpty { return null }
        return BookEntity(
            title = name, author = author.ifBlank { properNames(match?.authors.orEmpty()) }.ifBlank { UNKNOWN_AUTHOR }, isbn = isbn,
            genre = genre.ifBlank { match?.let { genreFromSubjects(it.subjects) } ?: if (isTextbook(name)) "Didáticos" else "" },
            year = year ?: match?.year ?: 0, location = location, photoPath = null, totalQuantity = copies, availableQuantity = copies, pageCount = match?.pages
        )
    }

    companion object {
        private val SPACES = Regex("\\s+")
        // "(ALUNO)" sozinho não basta: as editoras o escrevem também nos livros de literatura.
        private val TEXTBOOK = Regex("ensino (fundamental|medio)|livro do (aluno|professor)|manual do professor")
        private val PARTICLES = setOf("de", "da", "do", "das", "dos", "e", "di", "del", "van", "von")

        /** Os didáticos dizem no título para que série são; as bases quase nunca dizem o assunto deles. */
        internal fun isTextbook(title: String) = TEXTBOOK.containsMatchIn(title.normalizeForSearch())

        /** "IAN MCEWAN" vira "Ian Mcewan"; o que já vem escrito como nome fica. */
        internal fun properNames(authors: String): String = authors.split(',').joinToString(", ") { one ->
            val name = one.replace(SPACES, " ").trim()
            if (name.none(Char::isLowerCase) && name.count(Char::isLetter) > 3) name.lowercase().split(' ').mapIndexed { i, w ->
                if (i > 0 && w in PARTICLES) w else w.replaceFirstChar(Char::titlecase)
            }.joinToString(" ") else name
        }

        fun encode(books: List<BookToFind>): String = JSONArray(books.map { b ->
            JSONObject().put("i", b.isbn).apply {
                if (b.title.isNotEmpty()) put("t", b.title); if (b.author.isNotEmpty()) put("a", b.author); if (b.genre.isNotEmpty()) put("g", b.genre)
                if (b.year != null) put("y", b.year); if (b.location.isNotEmpty()) put("l", b.location); if (b.copies != 1) put("n", b.copies)
            }
        }).toString()

        fun decode(text: String?): List<BookToFind> = runCatching {
            val all = JSONArray(text ?: "[]")
            (0 until all.length()).map { all.getJSONObject(it) }.map { o ->
                BookToFind(o.getString("i"), o.optString("t"), o.optString("a"), o.optString("g"), if (o.has("y")) o.getInt("y") else null, o.optString("l"), o.optInt("n", 1))
            }
        }.getOrDefault(emptyList())
    }
}
