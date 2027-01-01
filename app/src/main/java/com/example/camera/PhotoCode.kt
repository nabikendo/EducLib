package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.Binarizer
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.Result
import com.google.zxing.common.BitArray
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.oned.EAN13Reader
import com.google.zxing.oned.MultiFormatOneDReader
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Os códigos de livro e de carteirinha. Numa foto cheia de letras, os outros formatos acham código onde não tem. */
private val PHOTO_FORMATS = setOf(BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.QR_CODE)

/** O código que aparece numa foto da galeria, ou null. [formats] vazio procura todos os de livro e carteirinha. */
internal suspend fun readPhotoCode(context: Context, photo: Uri, formats: Set<BarcodeFormat>): String? = withContext(Dispatchers.Default) {
    // O tamanho médio resolve quase sempre e é rápido. O maior acha o código pequeno, de quem fotografou o livro inteiro.
    for (side in listOf(1600, 2600)) {
        val image = runCatching { openPhoto(context, photo, side)?.gray() }.getOrNull() ?: return@withContext null
        // runCatching também aqui: num aparelho com pouca memória, a foto grande pode não caber.
        runCatching { image.code(formats.ifEmpty { PHOTO_FORMATS }) }.getOrNull()?.let { return@withContext it }
        if (max(image.width, image.height) < side) break // a foto já estava no tamanho dela: ampliar não traz nada novo
    }
    null
}

/** A foto com o lado maior em até [side] pontos. Abre já reduzida, para uma foto de 50 MP não encher a memória. */
private fun openPhoto(context: Context, photo: Uri, side: Int): Bitmap? {
    fun <T> read(block: (java.io.InputStream) -> T): T? = context.contentResolver.openInputStream(photo)?.use(block)
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    read { BitmapFactory.decodeStream(it, null, size) }
    val longest = max(size.outWidth, size.outHeight)
    if (longest <= 0) return null
    val options = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((longest / side).coerceAtLeast(1)) }
    val image = read { BitmapFactory.decodeStream(it, null, options) } ?: return null
    val scale = side / max(image.width, image.height).toFloat()
    if (scale >= 1f) return image
    return Bitmap.createScaledBitmap(image, (image.width * scale).roundToInt().coerceAtLeast(1), (image.height * scale).roundToInt().coerceAtLeast(1), true).also { if (it !== image) image.recycle() }
}

private fun Bitmap.gray(): Gray {
    val light = ByteArray(width * height)
    val line = IntArray(width)
    for (y in 0 until height) {
        getPixels(line, 0, width, 0, y, width, 1)
        for (x in 0 until width) {
            val p = line[x]
            // Uma figura com fundo transparente conta como papel branco.
            light[y * width + x] = if (p ushr 24 < 128) -1 else (((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10).toByte()
        }
    }
    return Gray(light, width, height).also { recycle() }
}

/** A foto em tons de cinza, um byte por ponto. */
private class Gray(private val light: ByteArray, width: Int, height: Int) : LuminanceSource(width, height) {
    override fun getMatrix(): ByteArray = light
    override fun getRow(y: Int, row: ByteArray?): ByteArray =
        light.copyInto(row?.takeIf { it.size >= width } ?: ByteArray(width), 0, y * width, (y + 1) * width)

    fun quarterTurn(): Gray {
        val out = ByteArray(light.size)
        for (y in 0 until height) for (x in 0 until width) out[x * height + height - 1 - y] = light[y * width + x]
        return Gray(out, height, width)
    }

    /** Girada em 45°, com branco nos cantos que sobram. */
    fun eighthTurn(): Gray {
        val k = sqrt(0.5f)
        val side = ((width + height) * k).roundToInt()
        val out = ByteArray(side * side) { -1 }
        for (y in 0 until side) for (x in 0 until side) {
            val dx = x - side / 2f
            val dy = y - side / 2f
            val fromX = (width / 2f + (dx + dy) * k).roundToInt()
            val fromY = (height / 2f + (dy - dx) * k).roundToInt()
            if (fromX in 0 until width && fromY in 0 until height) out[y * side + x] = light[fromY * width + fromX]
        }
        return Gray(out, side, side)
    }

    /**
     * Procura o código em qualquer ponto e em qualquer posição. O de barras só é lido quando uma linha atravessa todas as
     * barras, por isso a foto também é olhada deitada e em 45°. O ISBN vale na hora; depois dele, um QR, que tem correção de
     * erros. Os outros não têm como se conferir, e uma linha de letras pode parecer um código: só valem com [tallBars].
     */
    fun code(formats: Set<BarcodeFormat>): String? {
        val others = formats - BarcodeFormat.QR_CODE
        var plain: String? = null
        fun lines(image: Gray): String? {
            for (ink in listOf(LocalRows(image), GlobalHistogramBinarizer(image))) {
                if (BarcodeFormat.EAN_13 in formats) ink.isbn()?.let { return it }
                if (plain == null) plain = read(ink, others)?.takeIf { ink.tallBars(it) }?.text?.trim()?.ifEmpty { null }
            }
            return null
        }
        lines(this)?.let { return it }
        lines(quarterTurn())?.let { return it }
        if (BarcodeFormat.QR_CODE in formats) listOf(HybridBinarizer(this), GlobalHistogramBinarizer(this)).forEach { ink ->
            read(ink, setOf(BarcodeFormat.QR_CODE))?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        val bent = eighthTurn()
        return lines(bent) ?: lines(bent.quarterTurn()) ?: plain
    }

    /**
     * Procura um ISBN em cada ponto de cada linha onde um código poderia começar. O leitor da biblioteca só tenta o primeiro,
     * e numa capa cheia de letras e figuras ele quase nunca é o certo. Vale quando sai igual em duas linhas.
     */
    private fun Binarizer.isbn(): String? {
        val reader = EAN13Reader()
        val once = HashSet<String>()
        val step = (height / 256).coerceAtLeast(1)
        for (y in step / 2 until height step step) {
            val row = runCatching { getBlackRow(y, null) }.getOrNull() ?: continue
            for (turn in 1..2) { // a segunda volta é para o livro de cabeça para baixo
                var free = 0 // onde terminou a última barra
                var at = row.getNextSet(0)
                while (at < row.size) {
                    val gap = row.getNextUnset(at)
                    val second = row.getNextSet(gap)
                    val end = row.getNextUnset(second)
                    val third = (end - at) / 3f
                    // Começa com barra, espaço e barra da mesma largura, depois de um pedaço em branco.
                    if (at - free >= third * 3 && listOf(gap - at, second - gap, end - second).all { abs(it - third) <= third * 0.6f }) {
                        val text = runCatching { reader.decodeRow(y, row, intArrayOf(at, end), null).text }.getOrNull()
                        if (text != null && (text.startsWith("978") || text.startsWith("979")) && !once.add(text + turn)) return text
                    }
                    free = gap
                    at = second
                }
                row.reverse()
            }
        }
        return null
    }

    /** Uma barra é alta, e uma letra é baixa: o código tem de sair igual em linhas seguidas, numa faixa de um décimo da largura dele. */
    private fun Binarizer.tallBars(found: Result): Boolean {
        val (from, to) = found.resultPoints.takeIf { it.size >= 2 } ?: return false
        val wide = abs(to.x - from.x)
        val step = (wide / 100).roundToInt().coerceAtLeast(1)
        val reader = MultiFormatOneDReader(mapOf(DecodeHintType.POSSIBLE_FORMATS to setOf(found.barcodeFormat)))
        fun same(y: Int): Boolean = y in 0 until height && getBlackRow(y, null).let { row ->
            // De cabeça para baixo, as barras vêm de trás para a frente.
            listOf(false, true).any { back -> runCatching { if (back) row.reverse(); reader.decodeRow(y, row, null).text == found.text }.getOrDefault(false) }
        }
        val start = from.y.roundToInt()
        val up = generateSequence(start - step) { it - step }.takeWhile(::same).take(10).count()
        val down = generateSequence(start + step) { it + step }.takeWhile(::same).take(10).count()
        return up + down >= 9
    }

    private fun read(ink: Binarizer, formats: Set<BarcodeFormat>): Result? = runCatching {
        MultiFormatReader().decode(BinaryBitmap(ink), mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to formats))
    }.getOrNull()
}

/** Decide o que é preto comparando com a vizinhança, e não com a linha inteira: lê código na sombra e serve de segunda opinião. */
private class LocalRows(source: LuminanceSource) : Binarizer(source) {
    private val ink = HybridBinarizer(source)
    override fun getBlackMatrix(): BitMatrix = ink.blackMatrix
    override fun getBlackRow(y: Int, row: BitArray?): BitArray = ink.blackMatrix.getRow(y, row)
    override fun createBinarizer(source: LuminanceSource): Binarizer = LocalRows(source)
}
