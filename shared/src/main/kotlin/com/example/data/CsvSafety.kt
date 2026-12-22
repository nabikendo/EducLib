package com.example.data

/**
 * Célula de CSV pronta para abrir no Excel ou no Planilhas. Um título que começa com =, +, - ou @
 * seria executado como fórmula; o apóstrofo faz a planilha tratá-lo como texto.
 */
fun csvCell(value: String): String {
    val clean = value.replace("\r", " ").replace("\n", " ")
    val risky = clean.trimStart().firstOrNull()?.let { it in "=+-@\t" } == true
    return "\"" + (if (risky) "'$clean" else clean).replace("\"", "\"\"") + "\""
}
