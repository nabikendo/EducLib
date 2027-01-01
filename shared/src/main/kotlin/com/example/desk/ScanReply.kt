package com.example.desk

import com.example.data.BookEntity
import com.example.network.IsbnLookup

/**
 * O que a câmera mostra depois de cada código. Ela continua aberta, e a resposta aparece por cima da imagem; só [done] a
 * fecha sozinha. Cada leitura cria uma resposta nova, mesmo com o texto igual, para o aviso aparecer de novo.
 */
class ScanReply(
    val title: String,
    val detail: String = "",
    val kind: Kind = Kind.OK,
    /** O livro lido, para mostrar a capa. */
    val book: BookEntity? = null,
    /** O que fazer agora. Fica escrito embaixo do visor até a próxima leitura; null deixa a frase do começo. */
    val next: String? = null,
    /** O que já foi lido ao todo, como "3 livros". */
    val tally: String? = null,
    /** Não há mais o que ler: a câmera mostra a resposta e fecha. */
    val done: Boolean = false,
    /** Um botão na própria resposta, como "Emprestar". Com ele a resposta não some sozinha. */
    val action: Action? = null,
    /** O que tocar na resposta abre, como a ficha do livro. */
    val onOpen: (() -> Unit)? = null
) {
    enum class Kind { OK, AGAIN, PROBLEM }
    class Action(val label: String, val run: () -> Unit)
}

/** A resposta para um código que não é de ninguém. Um ISBN é de um livro que falta cadastrar; o resto pode ser uma carteirinha antiga. */
internal fun unknownReply(code: String, next: String? = null, tally: String? = null): ScanReply {
    val isbn = IsbnLookup.isbnFrom(code)
    return if (isbn != null) ScanReply("Livro fora do acervo", "ISBN $isbn", ScanReply.Kind.PROBLEM, next = next, tally = tally)
    else ScanReply("Código sem cadastro", "“${code.trim().take(40)}” não é de nenhum leitor nem livro.", ScanReply.Kind.PROBLEM, next = next, tally = tally)
}

internal fun howManyBooks(count: Int): String? = when (count) { 0 -> null; 1 -> "1 livro"; else -> "$count livros" }
