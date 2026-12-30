package com.example.ui

import androidx.compose.ui.graphics.Color

/** Tons de lombada: terrosos e fechados, para a estante parecer uma estante e não um painel de cores. */
private val BookSpineTones = listOf(
    Color(0xFF2F5D50), Color(0xFF8A4B2F), Color(0xFF7D5E12),
    Color(0xFF3F566E), Color(0xFF65455E), Color(0xFF56642B),
    Color(0xFF7A2E3A), Color(0xFF26606B), Color(0xFF4A4A78),
    Color(0xFF96512B), Color(0xFF3D4A3A), Color(0xFF5B4636)
)

fun bookSpineTone(title: String, author: String = ""): Color {
    var h = 2166136261L // FNV-1a: espalha bem até títulos parecidos
    (title + "|" + author).lowercase().forEach { h = (h xor it.code.toLong()) * 16777619L and 0xffffffffL }
    // Os bits baixos do FNV variam pouco: sem misturar os altos, quase todo livro cai na mesma cor.
    val mixed = ((h xor (h ushr 15)) * 2654435761L ushr 16) and 0xffffL
    return BookSpineTones[(mixed % BookSpineTones.size).toInt()]
}
