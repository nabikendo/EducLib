package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.camera.ANY_FORMATS
import com.example.camera.CodeCamera
import com.example.desk.ScanReply
import com.example.network.IsbnLookup
import com.google.zxing.BarcodeFormat

/**
 * O que a câmera deve ler e o que ela oferece. [prompt] é a frase embaixo do visor; [typed], a que ajuda quem prefere digitar.
 * [isbn] lê só o código de barras de trás dos livros, o que evita pegar o QR de uma propaganda impressa na capa.
 * [many]: vários códigos, um atrás do outro, com som a cada leitura e o botão Concluir.
 * [gallery]: deixa ler o código de uma foto guardada no aparelho.
 */
data class ScanTarget(
    val prompt: String, val typed: String = "O número que fica embaixo das barras.",
    val isbn: Boolean = false, val many: Boolean = false, val gallery: Boolean = true
) {
    val formats: Set<BarcodeFormat> get() = if (isbn) setOf(BarcodeFormat.EAN_13) else ANY_FORMATS

    companion object {
        val BOOK_ISBN = ScanTarget("Aponte para o código de barras de trás do livro", "Ele fica embaixo das barras, atrás do livro.", isbn = true)
        val CATALOG = ScanTarget("Aponte para o código do livro")
        val DESK = ScanTarget("Aponte para a carteirinha ou para o código do livro", "O número da carteirinha ou o que fica embaixo das barras do livro.", many = true)
        val INVENTORY = ScanTarget("Aponte para o código do livro", many = true)
    }
}

/**
 * A câmera que lê um código e fecha: cadastro de livro e busca na internet. Devolve a função que a abre. [onCode] recebe o
 * texto lido; fechar a câmera sem ler não chama nada.
 */
@Composable
fun rememberCodeScanner(onCode: (String) -> Unit): (ScanTarget) -> Unit {
    val latest by rememberUpdatedState(onCode)
    val context = LocalContext.current
    var target by remember { mutableStateOf<ScanTarget?>(null) }
    var reply by remember { mutableStateOf<ScanReply?>(null) }
    target?.let { open ->
        CodeCamera(open, reply, onClose = { target = null }, onCode = { code ->
            if (open.isbn && IsbnLookup.isbnFrom(code) == null) reply = ScanReply("Este código não é de livro", "Procure o que começa com 978 ou 979.", ScanReply.Kind.PROBLEM)
            else { target = null; AppPrefs.vibrateOnly(context); latest(code) }
        })
    }
    return { reply = null; target = it }
}

/** A câmera que continua aberta: [onCode] devolve o que ela mostra depois de cada código. Devolve a função que a abre. */
@Composable
internal fun rememberLiveScanner(target: ScanTarget, onCode: (String) -> ScanReply): () -> Unit {
    val latest by rememberUpdatedState(onCode)
    var open by remember { mutableStateOf(false) }
    var reply by remember { mutableStateOf<ScanReply?>(null) }
    if (open) CodeCamera(target, reply, onCode = { reply = latest(it) }, onClose = { open = false })
    return { reply = null; open = true }
}
