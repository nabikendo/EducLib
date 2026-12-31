package com.example.print

/**
 * O texto que acompanha a imagem da carteirinha ao enviar. Quem lê é o aluno ou o professor, no celular dele. Os nomes dos
 * botões são os das ajudas oficiais em português da Carteira do Google e da Samsung Wallet.
 */
fun cardMessage(info: TicketInfo): String = buildString {
    appendLine("Sua carteirinha da biblioteca")
    appendLine()
    appendLine("Guarde esta imagem e mostre o QR code no balcão.")
    appendLine()
    appendLine("Se quiser, coloque na carteira do celular:")
    append("• Carteira do Google: toque em Adicionar à Carteira › Foto e escolha esta imagem.")
    // A Samsung só aceita o número digitado. O código do professor é o nome dele, e não um número.
    if (info.code != info.name) {
        appendLine()
        append("• Samsung Wallet: em Fidelidades, toque em Inserir número manualmente e digite ${info.code}.")
    }
}
