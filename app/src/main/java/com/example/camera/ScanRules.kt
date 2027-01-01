package com.example.camera

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.google.zxing.BarcodeFormat

/** O que aparece em livros, etiquetas e carteirinhas, inclusive as feitas por outros sistemas de biblioteca. */
internal val ANY_FORMATS = setOf(
    BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E, BarcodeFormat.CODE_39, BarcodeFormat.CODE_93,
    BarcodeFormat.CODE_128, BarcodeFormat.CODABAR, BarcodeFormat.ITF, BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC
)

/** Códigos curtos ou sem dígito de conferência: uma leitura só pode sair errada, então valem quando duas seguidas dizem o mesmo. */
private val WEAK = setOf(BarcodeFormat.CODE_39, BarcodeFormat.CODABAR, BarcodeFormat.ITF, BarcodeFormat.EAN_8, BarcodeFormat.UPC_E)

/**
 * Escolhe as leituras que valem. A câmera entrega o mesmo código muitas vezes por segundo, e ela fica aberta entre um livro
 * e outro: um código só vale de novo depois de passar [GONE_MS] fora da imagem.
 */
internal class ReadFilter {
    private val seen = HashMap<String, Long>()
    private var acceptedAt = Long.MIN_VALUE / 2
    private var doubtful: String? = null

    /** [waiting]: a tela está perguntando alguma coisa. Nada vale, mas o que continua na frente da câmera segue contando como já lido. */
    fun accept(code: String, format: BarcodeFormat?, now: Long, waiting: Boolean = false): Boolean {
        seen[code]?.let { last -> if (now - last < GONE_MS) { seen[code] = now; return false } }
        if (waiting || now - acceptedAt < REST_MS) return false
        if (format in WEAK && doubtful != code) { doubtful = code; return false }
        keep(code, now)
        return true
    }

    /** Um código que chegou por outro caminho, digitado ou de uma foto: a câmera não o repete em seguida. */
    fun keep(code: String, now: Long) {
        doubtful = null
        seen[code] = now
        acceptedAt = now
    }

    internal companion object {
        const val GONE_MS = 2_500L
        /** Um respiro depois de cada leitura, para dar tempo de trocar o livro. */
        const val REST_MS = 700L
    }
}

/**
 * Onde ficam as peças da câmera. [beside]: a resposta cabe ao lado do botão de fechar. [low]: a janela é baixa, e a barra
 * divide a linha com Concluir. [stacked]: a janela é estreita para o tamanho da letra, e o botão da resposta desce uma linha.
 */
internal data class CameraLayout(val pill: DpRect, val beside: Boolean, val low: Boolean, val stacked: Boolean)

/**
 * A pílula no meio do espaço livre entre a resposta, no alto, e a barra, embaixo. O lugar da resposta e o do botão Concluir
 * ficam reservados desde o começo: se o visor andasse a cada leitura, a pessoa teria de mirar de novo.
 * [top] e [bottom] são as margens do sistema, e [text] é quanto a letra está maior que o normal.
 */
internal fun cameraLayout(width: Dp, height: Dp, top: Dp, bottom: Dp, text: Float): CameraLayout {
    val low = height < 560.dp
    val beside = low || width >= 720.dp
    val grown = text.coerceIn(1f, 1.5f)
    val stacked = width - (if (beside) (EDGE + CLOSE + GAP) * 2 else 32.dp) < 300.dp * text
    val reply = 76.dp * grown + if (stacked && !low) 58.dp else 0.dp
    val above = top + EDGE + if (beside) maxOf(reply, CLOSE) + GAP else CLOSE + GAP + reply + GAP
    val below = bottom + EDGE + BAR * grown + GAP + if (low) 0.dp else FINISH * grown + GAP
    val hint = GAP + 46.dp * grown
    val wide = min(width - 48.dp, 460.dp).coerceAtLeast(120.dp)
    val free = height - above - below - hint
    // Numa janela muito baixa a resposta passa por cima do visor; ele não fica menor do que dá para mirar.
    val tall = (wide * 0.46f).coerceAtMost(free).coerceAtLeast(88.dp)
    val y = (above + ((free - tall) / 2).coerceAtLeast(0.dp)).coerceAtMost((height - below - tall).coerceAtLeast(0.dp))
    val x = (width - wide) / 2
    return CameraLayout(DpRect(x, y, x + wide, y + tall), beside, low, stacked)
}

internal val EDGE = 12.dp
internal val GAP = 12.dp
internal val CLOSE = 48.dp
internal val BAR = 66.dp
internal val FINISH = 52.dp

/** Os aumentos do botão de zoom, até onde a câmera vai. Só 1 quer dizer que ela não aproxima. */
internal fun zoomSteps(max: Float): List<Float> = listOf(1f, 2f, 3f).filter { it <= max + 0.01f }.ifEmpty { listOf(1f) }

/** O próximo aumento depois de [now], que pode estar entre dois por causa dos dedos; do último, volta ao começo. */
internal fun nextZoom(now: Float, max: Float): Float = zoomSteps(max).firstOrNull { it > now + 0.05f } ?: 1f

/** "1×", "1,5×". */
internal fun zoomText(zoom: Float): String = (if (zoom % 1f < 0.05f || zoom % 1f > 0.95f) "${Math.round(zoom)}" else "%.1f".format(java.util.Locale.ROOT, zoom).replace('.', ',')) + "×"
