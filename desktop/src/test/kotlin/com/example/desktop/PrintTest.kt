package com.example.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.print.*
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.GenericMultipleBarcodeReader
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Lê de volta, a partir dos pixels, o que foi desenhado: se o leitor não entende, a impressão não serve. */
class PrintTest {
    private val measurer = TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr)
    private val hints = mapOf(DecodeHintType.TRY_HARDER to true)

    private fun ImageBitmap.source(): BinaryBitmap {
        val image = toAwtImage()
        return BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, image.getRGB(0, 0, width, height, null, 0, width))))
    }
    private fun ImageBitmap.read() = MultiFormatReader().decode(source(), hints).text
    private fun ImageBitmap.save(name: String) = File("build/telas").apply { mkdirs() }.let { ImageIO.write(toAwtImage(), "png", File(it, "$name.png")) }

    private fun student(name: String, id: String) = BorrowerEntity(1, name, "Aluno", id, "63 90000-0000", "8º A")
    private fun book(title: String, isbn: String = "") = BookEntity(id = 1, title = title, author = "Jorge Amado", genre = "Romance", year = 1937, location = "Corredor B", photoPath = null, totalQuantity = 1, availableQuantity = 1, isbn = isbn)

    @Test fun studentCard_carriesTheEnrolment_andNeverThePhone() {
        val info = ticketOf(student("Ana Beatriz Conceição de Souza Albuquerque", "2024001"))
        val image = renderTicketImage(info, measurer).also { it.save("carteirinha") }
        assertEquals("2024001", image.read())
        assertTrue(info.fields.none { "90000" in it.second })
    }

    @Test fun accentsSurvive_andTeachersOfTheSameSubjectDiffer() {
        val a = ticketOf(BorrowerEntity(1, "João Conceição", "Professor", "Matemática"))
        val b = ticketOf(BorrowerEntity(2, "Inês Araújo", "Professor", "Matemática"))
        assertEquals("João Conceição", renderTicketImage(a, measurer).also { it.save("professor") }.read())
        assertEquals("Inês Araújo", renderTicketImage(b, measurer).read())
    }

    @Test fun labels_readIsbnAndShortenLongTitles() {
        assertEquals("9788535914061", renderLabelImage(labelOf(book("Capitães da Areia", "978-85-359-1406-1")), measurer).also { it.save("etiqueta") }.read())
        assertEquals("Memorias Postumas de", renderLabelImage(labelOf(book("Memórias Póstumas de Brás Cubas e Outros Contos")), measurer).read())
        assertEquals(false, bookCode(book("X", "9788535914060")).isIsbn)
    }

    @Test fun aFullSheetOfCards_isReadableCardByCard() {
        val infos = (1..6).map { ticketOf(student("Aluno Número $it", "20240$it")) }
        val page = renderSheet(SheetKind.TICKETS, 6) { drawTicket(infos[it], measurer) }.also { it.save("folha-carteirinhas") }
        val found = GenericMultipleBarcodeReader(MultiFormatReader()).decodeMultiple(page.source(), hints).map { it.text }.toSet()
        assertEquals(infos.map { it.code }.toSet(), found)
    }

    @Test fun theBankCard_hasTheSizeOfABankCard_andIsReadable() {
        val long = ticketOf(student("Ana Beatriz Conceição de Souza Albuquerque", "2024001"))
        val image = renderTicketImage(long, measurer, CardFormat.BANK).also { it.save("cartao") }
        assertEquals("2024001", image.read())
        val teacher = ticketOf(BorrowerEntity(1, "João Conceição", "Professor", "Matemática"))
        assertEquals("João Conceição", renderTicketImage(teacher, measurer, CardFormat.BANK).also { it.save("cartao-professor") }.read())

        // Em 300 dpi, 53,98 × 85,6 mm. A cor vai até a linha de corte, inclusive no canto.
        val page = renderSheet(SheetKind.CARDS, 1) { drawPrintedTicket(teacher, measurer, CardFormat.BANK) }.toAwtImage()
        fun isPaper(x: Int, y: Int) = (page.getRGB(x, y) and 0xFFFFFF) == 0xF0DFC4
        val row = (0 until page.width).filter { isPaper(it, 420) }
        val column = (0 until page.height).filter { isPaper(row.first() + 20, it) }
        assertEquals(638.0, (row.last() - row.first() + 1).toDouble(), 4.0)
        assertEquals(1011.0, (column.last() - column.first() + 1).toDouble(), 4.0)
        assertTrue(isPaper(row.first() + 5, column.first() + 5), "o canto não pode ficar branco")
    }

    @Test fun aFullSheetOfBankCards_isReadableCardByCard() {
        assertEquals(9, SheetKind.CARDS.perPage)
        val infos = (1..9).map { ticketOf(student("Aluno Número $it", "20240$it")) }
        val page = renderSheet(SheetKind.CARDS, 9) { drawPrintedTicket(infos[it], measurer, CardFormat.BANK) }.also { it.save("folha-cartoes") }
        val found = GenericMultipleBarcodeReader(MultiFormatReader()).decodeMultiple(page.source(), hints).map { it.text }.toSet()
        assertEquals(infos.map { it.code }.toSet(), found)
    }

    @Test fun theMessage_givesTheNumberOnlyWhenThereIsOne() {
        val withNumber = cardMessage(ticketOf(student("Ana Souza", "2024001")))
        assertTrue("digite 2024001." in withNumber && "Carteira do Google" in withNumber, withNumber)
        assertTrue("Ana" !in withNumber && "8º A" !in withNumber && "90000" !in withNumber, "a imagem já diz de quem é")
        val teacher = cardMessage(ticketOf(BorrowerEntity(1, "João Conceição", "Professor", "Matemática")))
        assertTrue("Carteira do Google" in teacher && "Samsung" !in teacher, teacher)
    }

    @Test fun theChosenSize_isRemembered() {
        val dir = java.nio.file.Files.createTempDirectory("educlib-carteirinha")
        assertEquals(CardFormat.TICKET, DesktopPreferences(dir).cardFormat)
        DesktopPreferences(dir).cardFormat = CardFormat.BANK
        assertEquals(CardFormat.BANK, DesktopPreferences(dir).cardFormat)
    }

    @Test fun aFullSheetOfLabels_fitsThePage() {
        val infos = (1..24).map { labelOf(book("Livro $it", "9788535914061")) }
        val page = renderSheet(SheetKind.LABELS, 24) { drawLabel(infos[it], measurer) }.also { it.save("folha-etiquetas") }
        assertEquals(2480 to 3508, page.width to page.height)
        assertEquals("9788535914061", page.read())
    }

    /** O caminho inteiro da impressora, menos o papel: 7 carteirinhas viram 2 folhas e a última tem só uma. */
    @Test fun printerPages() {
        val infos = (1..7).map { ticketOf(student("Aluno $it", "90$it")) }
        val pages = sheetsOf(SheetKind.TICKETS, infos.size) { drawTicket(infos[it], measurer) }
        assertEquals(2, pages.numberOfPages)
        val paper = java.awt.image.BufferedImage(1786, 2526, java.awt.image.BufferedImage.TYPE_INT_RGB)
        val g = paper.createGraphics().apply { color = java.awt.Color.WHITE; fillRect(0, 0, 1786, 2526); scale(3.0, 3.0) }
        assertEquals(java.awt.print.Printable.PAGE_EXISTS, pages.getPrintable(1).print(g, pages.getPageFormat(1), 1))
        assertEquals("907", MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(1786, 2526, paper.getRGB(0, 0, 1786, 2526, null, 0, 1786)))), hints).text)
        assertEquals(java.awt.print.Printable.NO_SUCH_PAGE, pages.getPrintable(1).print(g, pages.getPageFormat(1), 2))
    }

    @Test fun fileNamesWorkOnWindowsToo() {
        assertEquals("carteirinha-ana-conceicao", fileName("carteirinha", "Ana / Conceição?"))
        assertEquals("etiqueta-sem-nome", fileName("etiqueta", "???"))
    }
}
