package com.example.summary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** O trecho da descrição do catálogo que vira resumo. */
class SummaryPickerTest {
    private val story = "Na vila de Pedra Funda, a menina Joana descobre que o rio guarda um segredo antigo da sua família. Com o amigo Bento, ela decide subir até a nascente antes que a barragem fique pronta."
    private fun pick(text: String, title: String = "O Rio de Joana", author: String = "Lia Prado") = SummaryPicker.pick(text, title, author)?.takeIf { it.score >= SummaryPicker.GOOD }?.text

    @Test fun theAdsBeforeAndAfterStayOut() {
        assertEquals(story, pick("Edição especial com capa dura e brindes! Vencedor do Prêmio Jabuti. $story Lia Prado nasceu em Goiás e é autora de dez livros. Compre já."))
        assertEquals(story, pick("<p><b>MAIS DE 100 MIL CÓPIAS VENDIDAS</b></p><p>$story</p><p>Um livro imperdível.</p>"))
        assertEquals(story, pick("“$story”"))
    }

    @Test fun aTextThatDoesNotTellTheStoryGivesNothing() {
        assertNull(pick("Um clássico da literatura brasileira, obra indispensável para estudantes. Edição com texto integral, notas e questões de vestibular."))
        assertNull(pick("Você já pensou em mudar de vida? Este é o livro que você precisa ler agora!"))
        assertNull(pick("")); assertNull(pick("Romance."))
        assertNull(pick("In the village of Stone, the girl Joana finds out that the river keeps an old secret of her family and decides to go up to the spring with her friend Ben."))
        assertNull(pick("En la aldea, la niña Juana descubre que el río guarda un secreto de su familia y decide subir con su amigo Benito hasta la fuente antes de que las obras terminen."))
    }

    @Test fun itNeverStartsInTheMiddleNorEndsCut() {
        assertEquals(story, pick("Mas ela também tem medo do escuro e da casa do avô, onde mora um segredo. $story"))
        // O catálogo cortou a última frase: fica o que está inteiro.
        assertEquals(story, pick("$story Enquanto isso, na cidade, o prefeito promete que ninguém vai perder a cas"))
        assertNull(pick("Na vila de Pedra Funda, a menina Joana descobre que o rio guarda um segredo antigo da família e decide subir até a nasc"))
        assertNull(pick("O rio sabe tudo\", diz a avó da menina Joana, que vive na vila e decide descobrir o segredo da família antes do fim do \"verão\" na \"casa velha."))
    }

    @Test fun abbreviationsDoNotEndASentence() {
        assertEquals(listOf("O Dr. Silva e D. Ana moram no séc. Dois.", "Eles fogem!", "E voltam... cansados."), SummaryPicker.sentences("O Dr. Silva e D. Ana moram no séc. Dois. Eles fogem! E voltam... cansados."))
    }
}
