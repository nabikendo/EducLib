package com.example.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** O código lido de uma foto da galeria: torta, de longe, deitada, e a foto que não tem código nenhum. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PhotoCodeTest {
    @get:Rule val folder = TemporaryFolder()
    private val isbn = "9788535914849"
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(50, 50, 50) }

    /** Uma folha de livro fotografada, com letras e, no meio, o código com [wide] pontos de largura, girado em [angle] graus. */
    private fun photo(width: Int, height: Int, wide: Int, angle: Float, code: String? = isbn, format: BarcodeFormat = BarcodeFormat.EAN_13, seed: Int = 1): Uri {
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.drawColor(Color.rgb(228, 222, 210))
        val random = Random(seed)
        text.textSize = height / 45f
        repeat(34) { line -> canvas.drawText((1..14).joinToString(" ") { "lorem|il1|HIM|0${random.nextInt(99)}|amor".split('|').random(random) }, width * .05f, height * (line + 2) / 37f, text) }
        if (code != null) {
            canvas.save()
            canvas.rotate(angle, width / 2f, height / 2f)
            val tall = if (format == BarcodeFormat.QR_CODE) wide.toFloat() else wide * .45f
            val left = (width - wide) / 2f; val top = (height - tall) / 2f
            canvas.drawRect(RectF(left - wide * .12f, top - wide * .08f, left + wide * 1.12f, top + tall + wide * .08f), Paint().apply { color = Color.WHITE })
            if (format == BarcodeFormat.QR_CODE) {
                val matrix = MultiFormatWriter().encode(code, format, 0, 0)
                val unit = wide.toFloat() / matrix.width
                for (y in 0 until matrix.height) for (x in 0 until matrix.width) if (matrix[x, y]) canvas.drawRect(left + x * unit, top + y * unit, left + (x + 1) * unit, top + (y + 1) * unit, Paint().apply { color = Color.BLACK })
            } else canvas.bars(code, format, left, top, wide, tall)
            canvas.restore()
        }
        return Uri.fromFile(folder.newFile().apply { outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 88, it) } })
    }
    private fun Canvas.bars(code: String, format: BarcodeFormat, left: Float, top: Float, wide: Int, tall: Float) {
        val (modules, bars) = barsOf(code, format)
        val unit = wide.toFloat() / modules
        for (b in bars) drawRect(left + b.first * unit, top, left + (b.last + 1) * unit, top + tall, ink)
    }
    private fun read(photo: Uri, formats: Set<BarcodeFormat> = emptySet()) = runBlocking { readPhotoCode(ApplicationProvider.getApplicationContext(), photo, formats) }

    @Test fun readsTheBookInAnyPosition() {
        for (angle in listOf(0f, 12f, -20f, 45f, -45f, 60f, 90f, 135f, 180f, 200f))
            assertEquals("girado em $angle graus", isbn, read(photo(1500, 2000, 620, angle)))
    }

    @Test fun readsACodeTakenFromFarAway() {
        // O livro inteiro na foto de um celular de 12 MP: o código ocupa um décimo da largura.
        assertEquals(isbn, read(photo(3000, 4000, 330, 0f)))
        assertEquals(isbn, read(photo(3000, 4000, 420, 3f)))
    }

    @Test fun readsTheReaderCard() {
        assertEquals("2024001", read(photo(1200, 900, 300, 8f, "2024001", BarcodeFormat.QR_CODE)))
        assertEquals("2024001", read(photo(1200, 900, 500, 0f, "2024001", BarcodeFormat.CODE_128)))
    }

    @Test fun forABook_theQrOfAnAdIsIgnored() {
        assertNull(read(photo(1200, 1200, 400, 0f, "https://example.com", BarcodeFormat.QR_CODE), setOf(BarcodeFormat.EAN_13)))
    }

    @Test fun theBookWinsOverTheQrOfAnAd_onTheSameCover() {
        val image = BitmapFactory.decodeFile(photo(1200, 1600, 480, 0f).path!!).copy(Bitmap.Config.ARGB_8888, true)
        val ad = BitmapFactory.decodeFile(photo(700, 700, 420, 0f, "https://example.com", BarcodeFormat.QR_CODE).path!!)
        Canvas(image).drawBitmap(ad, null, RectF(40f, 40f, 440f, 440f), null)
        assertEquals(isbn, read(Uri.fromFile(folder.newFile().apply { outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 90, it) } })))
    }

    @Test fun aPageWithoutACode_inventsNothing() {
        // Letras retas, como estas, lembram barras: com uma leitura só, apareciam códigos.
        repeat(8) { assertNull("página $it", read(photo(1500, 2000, 0, 0f, code = null, seed = it + 10))) }
    }

    @Test fun aPictureWithoutBackground_isReadAsPaper() {
        val image = Bitmap.createBitmap(700, 400, Bitmap.Config.ARGB_8888)
        Canvas(image).bars(isbn, BarcodeFormat.EAN_13, 60f, 60f, 580, 280f)
        assertEquals(isbn, read(Uri.fromFile(folder.newFile().apply { outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } })))
    }

    @Test fun aFileThatIsNotAPhoto_isJustNotFound() {
        val file = File(folder.root, "texto.jpg").apply { writeText("isto não é uma imagem") }
        assertNull(read(Uri.fromFile(file)))
        assertNull(read(Uri.fromFile(File(folder.root, "sumiu.jpg"))))
    }
}
