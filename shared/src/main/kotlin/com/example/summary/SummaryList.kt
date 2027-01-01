package com.example.summary

import com.example.data.isAuthorName
import com.example.ui.normalizeForSearch

private val APOSTROPHES = Regex("['’‘´`]")
private val NOT_A_WORD = Regex("[^a-z0-9]+")
private val ARTICLES = setOf("o", "a", "os", "as", "um", "uma")
/** "Cortiço, O": a forma das fichas de biblioteca. */
private val ARTICLE_LAST = Regex("^(.+),\\s*(o|a|os|as|um|uma)$", RegexOption.IGNORE_CASE)
private val SUBTITLE = Regex(":\\s+|\\s[-–—]\\s")
private val VOLUME = Regex("[\\s,]+((?i:volume|vol|livro|tomo|parte|v|n)\\.?\\s*)?(\\d+|[IVX]+)$")

/** As palavras de um texto, sem acento, sinal nem maiúscula: "Olhos d'Água" e "olhos d’água" dão o mesmo. */
internal fun words(text: String): List<String> =
    text.replace(APOSTROPHES, "").replace("&", " e ").normalizeForSearch().split(NOT_A_WORD).filter { it.isNotEmpty() }

/** O título sem o que muda de um catálogo para outro: "O Cortiço", "Cortiço, O" e "o cortico" são o mesmo livro. */
internal fun titleKey(title: String): String {
    val all = words(ARTICLE_LAST.find(title.trim())?.groupValues?.get(1) ?: title)
    return (if (all.size > 1 && all.first() in ARTICLES) all.drop(1) else all).joinToString(" ")
}

/** O título sem o que vem entre parênteses, partido no subtítulo: "Sapiens: uma breve história" dá dois pedaços. */
internal fun titleParts(title: String): List<String> = title.substringBefore(" (").substringBefore(" [").split(SUBTITLE).map { it.trim() }.filter { it.isNotEmpty() }

/** Um resumo pronto. [authors] são palavras do nome do autor; sem nenhuma, serve para qualquer autor. */
private class ReadySummary(val authors: List<String>, val text: String) {
    fun isBy(names: List<String>) = authors.any { a -> if (a.endsWith('*')) names.any { it.startsWith(a.dropLast(1)) } else a in names }
}

/**
 * Os resumos que já vêm com o EducLib (`resumos/RESUMOS.txt`), para os livros mais comuns nas bibliotecas. O arquivo vai dentro do app e
 * do programa de computador. Eles aparecem na ficha, mas não são gravados no livro: corrigir o arquivo corrige para todos.
 */
class SummaryList private constructor(private val byTitle: Map<String, List<ReadySummary>>) {
    internal val titles get() = byTitle.keys

    /**
     * O resumo do livro, ou null. Com o autor informado, ele precisa ser o do livro; só um título de quatro palavras ou mais, que não se
     * repete por acaso, dispensa isso. Sem autor, uma palavra só ("Helena") não basta para saber que livro é.
     */
    fun find(title: String, author: String): String? {
        val names = if (isAuthorName(author)) words(author) else emptyList()
        for (key in keysOf(title)) {
            val same = byTitle[key] ?: continue
            val hit = same.firstOrNull { it.isBy(names) } ?: same.firstOrNull { it.authors.isEmpty() }
                ?: same.singleOrNull()?.takeIf { key.split(' ').size >= if (names.isEmpty()) 2 else 4 }
            if (hit != null) return hit.text
        }
        return null
    }

    /** Primeiro o título inteiro; depois o subtítulo, que nas séries diz qual é o livro; por fim o começo. Cada um também sem o número do volume. */
    private fun keysOf(title: String): List<String> {
        val parts = titleParts(title)
        val names = listOf(title, title.substringBefore(" (")) + parts.drop(1).asReversed() + parts.take(1)
        return names.flatMap { listOf(it, it.replace(VOLUME, "")) }.map(::titleKey).filter { it.isNotEmpty() }.distinct()
    }

    companion object {
        /** Dentro do APK e do programa de computador (ver `resources` nos dois build.gradle.kts). */
        internal const val FILE = "/RESUMOS.txt"

        private val loading = lazy { parse(SummaryList::class.java.getResourceAsStream(FILE)?.use { it.readBytes().decodeToString() }.orEmpty()) }
        /** Lida na primeira vez, fora da tela: são centenas de linhas. */
        val ready: SummaryList get() = loading.value
        /** A mesma lista, se alguém já a leu. */
        internal val readyNow: SummaryList? get() = if (loading.isInitialized()) loading.value else null

        internal fun parse(text: String): SummaryList {
            val all = HashMap<String, MutableList<ReadySummary>>()
            for (line in text.lineSequence()) {
                val fields = line.split(" | ").map { it.trim() }
                if (line.startsWith("#") || fields.size != 3) continue
                val authors = fields[1].split(',').map { it.trim() }.filter { it.isNotEmpty() && it != "*" }
                val summary = ReadySummary(authors, fields[2])
                fields[0].split(" / ").map(::titleKey).distinct().forEach { all.getOrPut(it) { ArrayList(1) } += summary }
            }
            return SummaryList(all)
        }
    }
}
