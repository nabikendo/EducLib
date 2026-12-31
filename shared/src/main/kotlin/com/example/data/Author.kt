package com.example.data

import com.example.ui.normalizeForSearch

/**
 * O autor de um livro que nenhuma base soube dizer. A cópia de segurança e a sincronização recusam um autor em branco, e um
 * inventado enganaria; assim o livro entra no acervo e fica na lista do que falta conferir.
 */
const val UNKNOWN_AUTHOR = "Autor não informado"

private val NO_AUTHOR = setOf("", UNKNOWN_AUTHOR, "autor desconhecido", "desconhecido", "sem autor", "varios", "varios autores", "diversos").map { it.normalizeForSearch() }.toSet()

/** Falso para o que não é o nome de ninguém: "Autor não informado", "Vários autores". */
fun isAuthorName(author: String): Boolean = author.trim().normalizeForSearch() !in NO_AUTHOR

/** O autor, ou vazio se ninguém o informou. "Vários autores" é uma resposta, e fica. */
fun knownAuthor(author: String): String = author.trim().takeUnless { it == UNKNOWN_AUTHOR }.orEmpty()

val BookEntity.lacksAuthor: Boolean get() = knownAuthor(author).isEmpty()
