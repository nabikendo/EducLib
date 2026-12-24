package com.example.pdf

/**
 * Relatório em A4 montado de cima para baixo: cabeçalho, números em destaque, títulos, parágrafos e tabelas.
 * Quebra a página sozinho, repete o cabeçalho das tabelas e numera as páginas no fim. Serve para qualquer
 * relatório do app (turmas, histórico de um leitor...).
 * [running] é o texto do alto das páginas seguintes.
 */
class ReportDocument(private var title: String, private var subtitle: String, private val footer: String, private var running: String = title) {
    data class Column(val title: String, val weight: Float, val alignEnd: Boolean = false)

    private val pdf = PdfDocument(title)
    private lateinit var page: PdfPage
    private var y = 0f
    private val contentWidth = A4_WIDTH - 2 * MARGIN
    /** Índice da primeira página de cada parte. */
    private val starts = mutableListOf(0)

    init { newPage(first = true) }

    /**
     * Começa outra parte numa folha nova, com cabeçalho próprio e a numeração de volta ao 1: cada parte pode ser
     * impressa e entregue sozinha.
     */
    fun startPart(title: String, subtitle: String, running: String = title) {
        this.title = title; this.subtitle = subtitle; this.running = running
        starts += pdf.pageList.size
        newPage(first = true)
    }

    private fun newPage(first: Boolean = false) {
        page = pdf.addPage()
        if (first) {
            page.fillRect(0f, 0f, A4_WIDTH, 6f, ACCENT)
            page.text(MARGIN, 44f, "EducLib", PdfFont.BOLD, 9f, ACCENT)
            var top = 70f
            PdfText.wrap(title, PdfFont.BOLD, 20f, contentWidth, 2).forEach { page.text(MARGIN, top, it, PdfFont.BOLD, 20f, INK); top += 24f }
            PdfText.wrap(subtitle, PdfFont.REGULAR, 11f, contentWidth, 3).forEach { page.text(MARGIN, top - 4f, it, PdfFont.REGULAR, 11f, MUTED); top += 15f }
            page.line(MARGIN, top + 2f, A4_WIDTH - MARGIN, top + 2f, 0.6f, RULE)
            y = top + 24f
        } else {
            page.text(MARGIN, 34f, PdfText.fit(running, PdfFont.BOLD, 9f, contentWidth), PdfFont.BOLD, 9f, MUTED)
            page.line(MARGIN, 42f, A4_WIDTH - MARGIN, 42f, 0.4f, RULE)
            y = 62f
        }
    }

    private fun ensure(height: Float): Boolean {
        if (y + height <= BOTTOM) return false
        newPage()
        return true
    }

    fun spacer(height: Float = 10f) { y += height }

    /** Números grandes lado a lado, com a legenda embaixo. */
    fun figures(items: List<Pair<String, String>>) {
        if (items.isEmpty()) return
        ensure(54f)
        val w = contentWidth / items.size
        items.forEachIndexed { i, (value, label) ->
            val x = MARGIN + i * w
            page.text(x, y + 22f, PdfText.fit(value, PdfFont.BOLD, 22f, w - 8f), PdfFont.BOLD, 22f, INK)
            PdfText.wrap(label, PdfFont.REGULAR, 9f, w - 8f, 2).forEachIndexed { l, line -> page.text(x, y + 36f + l * 11f, line, PdfFont.REGULAR, 9f, MUTED) }
        }
        y += 62f
    }

    fun heading(text: String) {
        // Espaço para o título e a primeira linha da tabela que vem depois: ele não fica sozinho no pé da página.
        ensure(HEADING_WITH_ROW)
        y += 8f
        page.text(MARGIN, y + 13f, PdfText.fit(text, PdfFont.BOLD, 13f, contentWidth), PdfFont.BOLD, 13f, INK)
        y += 24f
    }

    fun paragraph(text: String, muted: Boolean = true, size: Float = 9.5f) {
        val lead = size * 1.35f
        PdfText.wrap(text, PdfFont.REGULAR, size, contentWidth).forEach { line ->
            ensure(lead)
            page.text(MARGIN, y + size, line, PdfFont.REGULAR, size, if (muted) MUTED else INK)
            y += lead
        }
        y += 4f
    }

    /** Tabela com linhas de até 3 linhas de texto por célula; [boldLast] destaca a última linha (total). */
    fun table(columns: List<Column>, rows: List<List<String>>, boldLast: Boolean = false) {
        require(columns.isNotEmpty() && rows.all { it.size == columns.size })
        val total = columns.sumOf { it.weight.toDouble() }.toFloat()
        val widths = columns.map { contentWidth * it.weight / total }
        val lead = 12f
        fun header() {
            page.fillRect(MARGIN, y, contentWidth, 20f, HEAD)
            var x = MARGIN
            columns.forEachIndexed { i, c ->
                val text = PdfText.fit(c.title, PdfFont.BOLD, 8.5f, widths[i] - 2 * PAD)
                val tx = if (c.alignEnd) x + widths[i] - PAD - PdfFont.BOLD.width(text, 8.5f) else x + PAD
                page.text(tx, y + 13.5f, text, PdfFont.BOLD, 8.5f, INK)
                x += widths[i]
            }
            y += 20f
        }
        // Não deixa o cabeçalho sozinho no pé da página.
        ensure(20f + lead + 2 * PAD)
        header()
        rows.forEachIndexed { r, row ->
            val font = if (boldLast && r == rows.lastIndex) PdfFont.BOLD else PdfFont.REGULAR
            val cells = row.mapIndexed { i, v -> PdfText.wrap(v, font, 9f, widths[i] - 2 * PAD, 3) }
            val h = cells.maxOf { it.size } * lead + 2 * PAD - 2f
            if (ensure(h)) header()
            if (r % 2 == 1) page.fillRect(MARGIN, y, contentWidth, h, STRIPE)
            var x = MARGIN
            cells.forEachIndexed { i, lines ->
                lines.forEachIndexed { l, line ->
                    val tx = if (columns[i].alignEnd) x + widths[i] - PAD - font.width(line, 9f) else x + PAD
                    page.text(tx, y + PAD + 7f + l * lead, line, font, 9f, INK)
                }
                x += widths[i]
            }
            y += h
            page.line(MARGIN, y, A4_WIDTH - MARGIN, y, 0.3f, RULE)
        }
        y += 14f
    }

    /** Termina o documento: numera as páginas e devolve os bytes do PDF. */
    fun build(): ByteArray {
        val pages = pdf.pageList
        pages.forEachIndexed { i, p ->
            p.line(MARGIN, A4_HEIGHT - 40f, A4_WIDTH - MARGIN, A4_HEIGHT - 40f, 0.4f, RULE)
            val start = starts.last { it <= i }
            val end = starts.firstOrNull { it > i } ?: pages.size
            val number = "Página ${i - start + 1} de ${end - start}"
            val left = PdfText.fit(footer, PdfFont.REGULAR, 8f, contentWidth - PdfFont.REGULAR.width(number, 8f) - 16f)
            p.text(MARGIN, A4_HEIGHT - 26f, left, PdfFont.REGULAR, 8f, MUTED)
            p.text(A4_WIDTH - MARGIN - PdfFont.REGULAR.width(number, 8f), A4_HEIGHT - 26f, number, PdfFont.REGULAR, 8f, MUTED)
        }
        return pdf.toByteArray()
    }

    private companion object {
        const val MARGIN = 48f
        const val PAD = 6f
        const val BOTTOM = A4_HEIGHT - 58f
        const val HEADING_WITH_ROW = 80f
        val ACCENT = PdfColor(0x2F, 0x6B, 0x4F)
        val INK = PdfColor(0x1F, 0x23, 0x21)
        val MUTED = PdfColor(0x5F, 0x66, 0x62)
        val RULE = PdfColor(0xD6, 0xDA, 0xD7)
        val HEAD = PdfColor(0xE8, 0xEF, 0xEB)
        val STRIPE = PdfColor(0xF6, 0xF8, 0xF7)
    }
}
