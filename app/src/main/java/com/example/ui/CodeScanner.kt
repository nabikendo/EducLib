package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

/**
 * O que a câmera deve ler. [formats] vazio lê qualquer código (QR das carteirinhas, etiquetas,
 * códigos de barras); [ScanTarget.BOOK_ISBN] lê só o código de barras de trás dos livros, o que
 * evita pegar o QR de uma propaganda impressa na capa.
 */
data class ScanTarget(val prompt: String, val formats: List<String> = emptyList(), val beep: Boolean = false) {
    companion object {
        val BOOK_ISBN = ScanTarget("Aponte para o código de barras de trás do livro", listOf(ScanOptions.EAN_13))
        val ANY_CODE = ScanTarget("Aponte para a carteirinha ou para o código do livro")
    }
}

/**
 * A câmera que lê códigos, num lugar só: cadastro de livro, busca no acervo, balcão, inventário e
 * carteirinhas usam esta mesma função. A permissão da câmera é pedida pela própria tela de leitura.
 *
 * Devolve a função que abre a câmera. [onCode] recebe o texto lido; fechar a câmera sem ler não chama nada.
 */
@Composable
fun rememberCodeScanner(onCode: (String) -> Unit): (ScanTarget) -> Unit {
    val latest by rememberUpdatedState(onCode)
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.trim()?.takeIf { it.isNotEmpty() }?.let { code ->
            AppPrefs.vibrateOnly(context)
            latest(code)
        }
    }
    return remember(launcher) { { target -> launcher.launch(target.toOptions()) } }
}

internal fun ScanTarget.toOptions(): ScanOptions = ScanOptions()
    .setOrientationLocked(false)
    .setBeepEnabled(beep && AppPrefs.sounds)
    .setPrompt(prompt)
    .apply { if (formats.isNotEmpty()) setDesiredBarcodeFormats(formats) }
