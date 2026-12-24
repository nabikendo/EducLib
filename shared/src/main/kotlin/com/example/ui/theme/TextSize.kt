package com.example.ui.theme

/**
 * Tamanho da letra escolhido em Ajustes, para quem enxerga pouco ou lê no celular.
 *
 * Multiplica o tamanho que a pessoa já usa no sistema: no Android, quem pôs letra grande nos ajustes do
 * aparelho ganha ainda mais. Vale para todo o app de uma vez, inclusive diálogos e menus, porque muda a
 * escala de fonte da tela inteira, e não o tamanho de cada texto.
 */
enum class TextSize(val label: String, val scale: Float) {
    NORMAL("Normal", 1.0f),
    GRANDE("Grande", 1.15f),
    MAIOR("Maior", 1.3f),
    ENORME("Enorme", 1.5f);

    /** A escala final, sobre a do sistema. */
    fun applyTo(systemFontScale: Float): Float = systemFontScale * scale

    companion object {
        val DEFAULT = NORMAL

        /** Lê o nome salvo; um nome desconhecido ou vazio volta ao normal. */
        fun fromName(name: String?): TextSize = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
