package com.example.print

import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.Isbn
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import java.text.Normalizer

/** Os quadradinhos ou barras de um código, sem margem. null quando o texto não cabe no formato. */
internal fun encodeCode(content: String, format: BarcodeFormat): BitMatrix? = runCatching {
    MultiFormatWriter().encode(content, format, 0, 0, mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.CHARACTER_SET to "UTF-8"))
}.getOrNull()

/**
 * O que o QR da carteirinha guarda: a matrícula do aluno. Professor não tem matrícula aqui (o campo
 * guarda a matéria, que se repete entre professores), então vale o nome.
 */
fun borrowerCode(borrower: BorrowerEntity): String =
    borrower.identifier.trim().takeIf { borrower.type == "Aluno" && it.isNotEmpty() && it != "Sem Matrícula" } ?: borrower.name.trim()

/** Código de barras do livro: ISBN válido vira EAN-13; o resto, Code 128 curto, para continuar legível impresso. */
data class BookCode(val text: String, val format: BarcodeFormat, val isIsbn: Boolean)

fun bookCode(book: BookEntity): BookCode {
    Isbn.toIsbn13(book.isbn)?.let { return BookCode(it, BarcodeFormat.EAN_13, true) }
    val plain = Normalizer.normalize(book.isbn.ifBlank { book.title }, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").filter { it.code in 32..126 }.trim()
    // A busca do acervo encontra o livro pelo começo do título.
    return BookCode(plain.take(20).trim().ifEmpty { "LIVRO ${book.id}" }, BarcodeFormat.CODE_128, false)
}

/** CDD sugerida pelo gênero: é só um ponto de partida, a bibliotecária confere. */
fun suggestedCdd(genre: String): String = when (genre.lowercase().trim()) {
    "poesia" -> "869.1"
    "história" -> "900"
    "didáticos", "didático" -> "370"
    "infantil", "infanto-juvenil" -> "028.5"
    "romance", "literatura clássica", "ficção científica", "mistério", "ficção", "literatura" -> "869.3"
    else -> "800"
}

/** Notação de autor simplificada: três letras do sobrenome e a inicial do título (sem artigo). */
fun authorNotation(author: String, title: String): String {
    val surname = author.trim().split(" ").lastOrNull().orEmpty()
    val articles = setOf("o", "a", "os", "as", "um", "uma", "the")
    val firstWord = title.trim().split(" ").firstOrNull { it.lowercase() !in articles }.orEmpty()
    return (surname.take(3).uppercase() + " " + firstWord.take(1).lowercase()).trim()
}
