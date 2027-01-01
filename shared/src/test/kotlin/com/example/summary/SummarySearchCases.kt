package com.example.summary

import com.example.data.UNKNOWN_AUTHOR
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A busca do resumo no catálogo, com respostas inventadas. Cada programa a roda com o leitor de JSON que usa de verdade. */
abstract class SummarySearchCases {
    private val story = "Na vila de Pedra Funda, a menina Joana descobre que o rio guarda um segredo antigo da sua família. Com o amigo Bento, ela decide subir até a nascente antes que a barragem fique pronta."

    private fun values(vararg text: String) = JSONArray(text.map { JSONObject().put("\$t", it) })
    private fun entry(id: String, title: String, author: String?, description: String) = JSONObject()
        .put("id", JSONObject().put("\$t", "http://www.google.com/books/feeds/volumes/$id")).put("dc\$title", values(title)).put("dc\$description", values(description))
        .apply { if (author != null) put("dc\$creator", values(author)) }
    private fun feed(vararg entries: JSONObject) = JSONObject().put("feed", JSONObject().put("entry", JSONArray(entries.toList()))).toString()
    private fun volume(description: String) = JSONObject().put("entry", JSONObject().put("dc\$description", values(description))).toString()
    private val cut = "Na vila de Pedra Funda, a menina Joana descobre que o rio guarda ..."

    private fun search(title: String, author: String, asked: MutableList<HttpUrl> = mutableListOf(), answer: (HttpUrl) -> String?) = runBlocking { SummarySearch.find(title, author) { url -> asked += url; answer(url) } }

    @Test fun theWholeDescriptionComesFromThePageOfTheEdition() {
        val asked = mutableListOf<HttpUrl>()
        val answer = search("O Rio de Joana: romance", "Lia Prado, Outro Nome", asked) { if (it.pathSegments.last() == "abc") volume("Edição de bolso. $story") else feed(entry("abc", "O rio de Joana", "Lia Prado", cut)) }
        assertEquals(SummaryAnswer.Found(story), answer)
        assertEquals("intitle:\"O Rio de Joana\" inauthor:\"Lia Prado\"", asked[0].queryParameter("q")); assertEquals("pt", asked[0].queryParameter("lr"))
        assertEquals("/books/feeds/volumes/abc", asked[1].encodedPath); assertEquals(2, asked.size)
    }

    @Test fun anotherBookNeverLendsItsSummary() {
        fun answerWith(title: String, author: String?) = search("O Rio de Joana", "Lia Prado") { if (it.pathSegments.last() == "x") volume(story) else feed(entry("x", title, author, cut)) }
        assertEquals(SummaryAnswer.Nothing, answerWith("O Rio de Joana", "Outra Pessoa"))
        assertEquals(SummaryAnswer.Nothing, answerWith("O Rio de Joana em quadrinhos", "Lia Prado"))
        assertEquals(SummaryAnswer.Found(story), answerWith("Rio de Joana, O", "PRADO, Lia"))
        assertEquals(SummaryAnswer.Found(story), answerWith("O Rio de Joana", null))
    }

    @Test fun theVolumesOfASeriesAreNotMixed() {
        assertTrue(SummarySearch.sameTitle("A Pedra", "A pedra: uma história")); assertTrue(SummarySearch.sameTitle("Terra Alta: A Queda", "A Queda"))
        assertFalse(SummarySearch.sameTitle("Terra Alta: A Queda", "Terra Alta: A Volta")); assertFalse(SummarySearch.sameTitle("Terra Alta: A Queda", "Terra")); assertFalse(SummarySearch.sameTitle("", "A Queda"))
    }

    @Test fun noAnswerIsNotTheSameAsNotFound() {
        assertEquals(SummaryAnswer.Offline, search("O Rio de Joana", "Lia Prado") { null })
        assertEquals(SummaryAnswer.Nothing, search("O Rio de Joana", "Lia Prado") { feed() })
        assertEquals(SummaryAnswer.Nothing, search("O Rio de Joana", "Lia Prado") { "não é json" })
        // A página da edição não respondeu: vale a descrição curta, se ela bastar.
        assertEquals(SummaryAnswer.Found(story), search("O Rio de Joana", "Lia Prado") { if (it.pathSegments.last() == "abc") null else feed(entry("abc", "O Rio de Joana", "Lia Prado", story)) })
    }

    @Test fun withoutAuthorOrTitleNothingLeavesTheDevice() {
        assertEquals(SummaryAnswer.Nothing, search("O Rio de Joana", UNKNOWN_AUTHOR) { error("não era para procurar") })
        assertEquals(SummaryAnswer.Nothing, search("—", "Lia Prado") { error("não era para procurar") })
    }
}
