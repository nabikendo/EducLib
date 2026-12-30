package com.example.ui.theme

/** Os dois estilos do app: vidro (inspirado no Liquid Glass da Apple) e Material 3 Expressive. */
enum class AppStyle(val label: String, val description: String) {
    VIDRO("Liquid Glass", "Barras de vidro que curvam a luz e o que passa por baixo"),
    EXPRESSIVE("Material 3 Expressive", "Cor em toda a tela, formas marcadas e movimento com mola")
}

enum class AppMode(val label: String) {
    SISTEMA("Automático"),
    CLARO("Claro"),
    ESCURO("Escuro"),
    // Preto puro no fundo: em tela AMOLED os pixels do fundo apagam e gastam menos bateria.
    AMOLED("AMOLED")
}
