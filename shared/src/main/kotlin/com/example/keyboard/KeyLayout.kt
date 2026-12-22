package com.example.keyboard

import androidx.compose.ui.geometry.Rect

/** Aparências do teclado. [SISTEMA] não mostra nada: vale o teclado do aparelho. */
enum class KeyboardTheme(val label: String, val description: String) {
    SISTEMA("Do aparelho", "O teclado que você já usa, com voz e sugestões"),
    MARFIM("Marfim", "Máquina de escrever clara, com aros de metal"),
    EBANO("Ébano", "Máquina de escrever preta, com letras claras"),
    DESTAQUE("Cor do tema", "Máquina de escrever na cor que você escolheu")
}

enum class KeyKind { TEXT, SHIFT, DELETE, LAYER, SPACE, ENTER, HIDE }

/** Uma tecla: o que mostra, o que escreve e o que aparece ao segurar. */
data class KeySpec(val label: String, val kind: KeyKind = KeyKind.TEXT, val more: String = "", val spoken: String = label)

internal data class PlacedKey(val key: KeySpec, val rect: Rect)

/** Acentos e variações que aparecem ao segurar a tecla, na ordem de uso em português. */
private val more = mapOf(
    'a' to "áãâàªä", 'e' to "éêèë", 'i' to "íîì", 'o' to "óôõºò", 'u' to "úüùû", 'c' to "çć", 'n' to "ñ", 'y' to "ý",
    '-' to "_–—", '/' to "\\|", '(' to "[{<", ')' to "]}>", '$' to "€£", '"' to "“”«»", '\'' to "’‘`", '+' to "=*", '.' to "…", '?' to "¿", '!' to "¡", 'º' to "ª°", '&' to "#", '%' to "‰"
)

private fun row(text: String) = text.map { KeySpec(it.toString(), more = more[it].orEmpty()) }

private val names = mapOf("." to "ponto", "," to "vírgula", "-" to "hífen", "/" to "barra", ":" to "dois-pontos", ";" to "ponto e vírgula", "(" to "abre parêntese", ")" to "fecha parêntese", "\"" to "aspas", "'" to "apóstrofo", "?" to "interrogação", "!" to "exclamação")
private fun List<KeySpec>.spoken() = map { k -> names[k.label]?.let { k.copy(spoken = it) } ?: k }

private val shift = KeySpec("⇧", KeyKind.SHIFT, spoken = "Maiúscula")
private val delete = KeySpec("⌫", KeyKind.DELETE, spoken = "Apagar")
private val bottom = { layer: String, spoken: String ->
    listOf(KeySpec(layer, KeyKind.LAYER, spoken = spoken)) + row(",").spoken() +
        listOf(KeySpec(" ", KeyKind.SPACE, spoken = "Espaço")) + row(".").spoken() + KeySpec("↵", KeyKind.ENTER, spoken = "Confirmar") + KeySpec("▾", KeyKind.HIDE, spoken = "Esconder o teclado")
}

internal val letters: List<List<KeySpec>> = listOf(row("qwertyuiop"), row("asdfghjklç"), listOf(shift) + row("zxcvbnm") + delete, bottom("123", "Números e sinais"))
internal val symbols: List<List<KeySpec>> = listOf(row("1234567890"), row("-/:;()&@\"º").spoken(), row("?!'+%$").spoken().let { it + row("_") } + delete, bottom("ABC", "Letras"))

/** Largura relativa de cada tecla. As de letra valem 1. */
private fun KeySpec.span(): Float = when (kind) {
    KeyKind.TEXT -> 1f
    KeyKind.SHIFT, KeyKind.DELETE, KeyKind.LAYER -> 1.42f
    KeyKind.SPACE -> 3.62f
    KeyKind.ENTER -> 1.55f
    KeyKind.HIDE -> 1.25f
}

/** Onde fica cada tecla numa área de [width] pixels. As fileiras são desencontradas, como numa máquina. */
internal fun placeKeys(rows: List<List<KeySpec>>, width: Float, top: Float, rowHeight: Float): List<PlacedKey> {
    val unit = width / 10.35f
    val shifts = listOf(-0.13f, 0.13f, 0f, 0f)
    return rows.flatMapIndexed { r, keys ->
        val total = keys.sumOf { it.span().toDouble() }.toFloat() * unit
        var x = (width - total) / 2 + shifts[r] * unit
        keys.map { k ->
            val w = k.span() * unit
            val gap = unit * 0.045f
            val size = minOf(unit - 2 * gap, rowHeight * 0.92f)
            val cy = top + rowHeight * (r + 0.5f)
            val half = if (k.kind == KeyKind.TEXT) size / 2 else w / 2 - gap
            PlacedKey(k, Rect(x + w / 2 - half, cy - size / 2, x + w / 2 + half, cy + size / 2)).also { x += w }
        }
    }
}

/** Estado das maiúsculas: um toque vale para uma letra, dois toques seguidos travam. */
internal enum class Caps {
    OFF, ONCE, LOCKED;
    fun tapped(quickly: Boolean): Caps = when (this) { OFF -> ONCE; ONCE -> if (quickly) LOCKED else OFF; LOCKED -> OFF }
    fun afterLetter(): Caps = if (this == ONCE) OFF else this
    fun apply(text: String): String = if (this == OFF) text else text.uppercase()
}
