package com.example.data

/*
 * Validação de ISBN sem Android. O leitor de código de barras (ZXing) entrega o texto;
 * estas funções decidem se é um ISBN válido e o devolvem na forma de 13 dígitos.
 */
object Isbn {
    /** Remove hífens e espaços. Mantém o X final do ISBN-10. */
    fun normalize(raw: String): String = raw.filterNot { it == '-' || it.isWhitespace() }.uppercase()

    /** true se o texto (com ou sem hífens) é um ISBN-10 ou ISBN-13 com dígito verificador correto. */
    fun isValid(raw: String): Boolean {
        val s = normalize(raw)
        return when (s.length) {
            10 -> isValidIsbn10(s)
            13 -> isValidIsbn13(s)
            else -> false
        }
    }

    /** ISBN na forma de 13 dígitos, ou null se não for válido. */
    fun toIsbn13(raw: String): String? {
        val s = normalize(raw)
        return when {
            s.length == 13 && isValidIsbn13(s) -> s
            s.length == 10 && isValidIsbn10(s) -> {
                val body = "978" + s.substring(0, 9)
                body + isbn13CheckDigit(body)
            }
            else -> null
        }
    }

    private fun isValidIsbn10(s: String): Boolean {
        if (!s.dropLast(1).all { it.isDigit() }) return false
        val last = s.last()
        if (!(last.isDigit() || last == 'X')) return false
        val sum = s.dropLast(1).mapIndexed { i, c -> (10 - i) * (c - '0') }.sum() +
            (if (last == 'X') 10 else last - '0')
        return sum % 11 == 0
    }

    private fun isValidIsbn13(s: String): Boolean {
        if (!s.all { it.isDigit() }) return false
        return isbn13CheckDigit(s.dropLast(1)) == s.last() - '0'
    }

    /** Dígito verificador do ISBN-13 para os 12 primeiros dígitos. */
    private fun isbn13CheckDigit(first12: String): Int {
        val sum = first12.mapIndexed { i, c -> (c - '0') * (if (i % 2 == 0) 1 else 3) }.sum()
        return (10 - sum % 10) % 10
    }
}
