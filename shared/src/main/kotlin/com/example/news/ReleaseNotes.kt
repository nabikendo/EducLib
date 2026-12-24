package com.example.news

/**
 * Novidades de cada versão, lidas de `novidades/NOVIDADES.md`. O mesmo arquivo vai dentro do app
 * Android (assets), do app do computador (resources) e vira o texto da release no GitHub, para os
 * três dizerem a mesma coisa.
 */

/** Um pedaço do texto das novidades. */
sealed interface NoteBlock {
    val text: String

    /** Linha só com **negrito**: título de um assunto. */
    data class Heading(override val text: String) : NoteBlock

    /** Linha começando com "- ". */
    data class Item(override val text: String) : NoteBlock

    /** Qualquer outro texto; linhas seguidas viram um parágrafo só. */
    data class Paragraph(override val text: String) : NoteBlock
}

/** O trecho "## X.Y.Z" do arquivo, com a parte do computador ("### Computador X.Y.Z") separada. */
data class NotesRelease(
    val version: String,
    val blocks: List<NoteBlock>,
    val desktopVersion: String? = null,
    val desktopBlocks: List<NoteBlock> = emptyList(),
)

/** O que mostrar para uma versão: o número e o texto dela. */
data class VersionNotes(val version: String, val blocks: List<NoteBlock>)

/** Em qual app as novidades vão aparecer. */
enum class NotesPlatform { ANDROID, DESKTOP }

object ReleaseNotes {
    private val VERSION_HEADING = Regex("""^##\s+(\d+(?:\.\d+)*)\s*$""")
    private val DESKTOP_HEADING = Regex("""^###\s+Computador\s+(\d+(?:\.\d+)*)\s*$""", RegexOption.IGNORE_CASE)
    private val HEADING_LINE = Regex("""^\*\*([^*]+)\*\*$""")

    /** Quantas versões, no máximo, aparecem de uma vez quando a pessoa pulou algumas atualizações. */
    const val MAX_VERSIONS = 3

    fun parse(markdown: String): List<NotesRelease> {
        val releases = mutableListOf<NotesRelease>()
        var version: String? = null
        var desktopVersion: String? = null
        val android = mutableListOf<String>()
        val desktop = mutableListOf<String>()

        fun flush() {
            val v = version ?: return
            releases += NotesRelease(v, blocksOf(android), desktopVersion, blocksOf(desktop))
            android.clear()
            desktop.clear()
            desktopVersion = null
        }

        var inComment = false
        for (raw in markdown.lineSequence()) {
            val line = raw.trimEnd()
            // Comentários HTML são instruções para quem escreve o arquivo, nunca texto para o leitor.
            if (inComment) {
                if (line.contains("-->")) inComment = false
                continue
            }
            if (line.trimStart().startsWith("<!--")) {
                if (!line.contains("-->")) inComment = true
                continue
            }
            val versionMatch = VERSION_HEADING.matchEntire(line.trim())
            if (versionMatch != null) {
                flush()
                version = versionMatch.groupValues[1]
                continue
            }
            if (version == null) continue
            val desktopMatch = DESKTOP_HEADING.matchEntire(line.trim())
            if (desktopMatch != null) {
                desktopVersion = desktopMatch.groupValues[1]
                continue
            }
            if (desktopVersion != null) desktop += line else android += line
        }
        flush()
        return releases
    }

    private fun blocksOf(lines: List<String>): List<NoteBlock> {
        val blocks = mutableListOf<NoteBlock>()
        val paragraph = StringBuilder()
        fun endParagraph() {
            if (paragraph.isNotEmpty()) blocks += NoteBlock.Paragraph(paragraph.toString())
            paragraph.clear()
        }
        for (raw in lines) {
            val line = raw.trim()
            when {
                line.isEmpty() -> endParagraph()
                line.startsWith("- ") || line.startsWith("* ") -> {
                    endParagraph()
                    blocks += NoteBlock.Item(line.drop(2).trim())
                }
                HEADING_LINE.matches(line) -> {
                    endParagraph()
                    blocks += NoteBlock.Heading(HEADING_LINE.matchEntire(line)!!.groupValues[1].trim())
                }
                line.startsWith("#") -> {
                    endParagraph()
                    blocks += NoteBlock.Heading(line.trimStart('#').trim())
                }
                else -> {
                    if (paragraph.isNotEmpty()) paragraph.append(' ')
                    paragraph.append(line)
                }
            }
        }
        endParagraph()
        return blocks
    }

    /** As novidades de uma versão exata, ou null se o arquivo não tem esse trecho. */
    fun forVersion(releases: List<NotesRelease>, platform: NotesPlatform, version: String): VersionNotes? =
        notesOf(releases, platform).firstOrNull { compareVersions(it.version, version) == 0 }

    /**
     * O que mostrar na primeira abertura depois de uma atualização. Lista vazia quer dizer "não mostre nada".
     *
     * - Instalação nova: nada, a pessoa ainda não conhece a versão anterior.
     * - Mesma versão de antes, ou uma mais antiga (voltou de versão): nada.
     * - Atualizou de uma versão que ainda não guardava a última vista: só a versão atual.
     * - Atualizou: as versões depois da última vista até a atual, da mais nova para a mais antiga,
     *   no máximo [MAX_VERSIONS].
     */
    fun toShow(
        releases: List<NotesRelease>,
        platform: NotesPlatform,
        lastSeen: String?,
        current: String,
        freshInstall: Boolean,
    ): List<VersionNotes> {
        if (lastSeen == null && freshInstall) return emptyList()
        if (lastSeen != null) {
            val comparison = compareVersions(current, lastSeen) ?: return emptyList()
            if (comparison <= 0) return emptyList()
        }
        return notesOf(releases, platform)
            .filter { notes ->
                val upToCurrent = compareVersions(notes.version, current)?.let { it <= 0 } ?: false
                val afterSeen = if (lastSeen == null) compareVersions(notes.version, current) == 0
                else compareVersions(notes.version, lastSeen)?.let { it > 0 } ?: false
                upToCurrent && afterSeen
            }
            .sortedWith { a, b -> compareVersions(b.version, a.version) ?: 0 }
            .take(MAX_VERSIONS)
    }

    private fun notesOf(releases: List<NotesRelease>, platform: NotesPlatform): List<VersionNotes> =
        releases.mapNotNull { release ->
            when (platform) {
                NotesPlatform.ANDROID -> VersionNotes(release.version, release.blocks).takeIf { it.blocks.isNotEmpty() }
                NotesPlatform.DESKTOP -> release.desktopVersion
                    ?.let { VersionNotes(it, release.desktopBlocks) }
                    ?.takeIf { it.blocks.isNotEmpty() }
            }
        }

    /** Compara "17.2.0" com "17.10.0" pelos números. Devolve null se alguma não for uma versão. */
    fun compareVersions(a: String, b: String): Int? {
        val left = parts(a) ?: return null
        val right = parts(b) ?: return null
        for (index in 0 until maxOf(left.size, right.size)) {
            val comparison = (left.getOrNull(index) ?: 0).compareTo(right.getOrNull(index) ?: 0)
            if (comparison != 0) return comparison
        }
        return 0
    }

    private fun parts(value: String): List<Int>? {
        val pieces = value.trim().removePrefix("v").removePrefix("V").substringBefore('-').split('.')
        if (pieces.isEmpty() || pieces.any { it.toIntOrNull() == null }) return null
        return pieces.map { it.toInt() }
    }
}

/** Um trecho de texto, em negrito ou não. */
data class NoteSpan(val text: String, val bold: Boolean)

/**
 * Converte o pouco de Markdown usado nas novidades em trechos para a tela: `**negrito**` vira negrito,
 * `[texto](endereço)` fica só com o texto e as crases somem. O app não abre endereços daqui.
 */
fun noteSpans(text: String): List<NoteSpan> {
    val clean = text
        .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
        .replace("`", "")
    val spans = mutableListOf<NoteSpan>()
    var bold = false
    for (piece in clean.split("**")) {
        if (piece.isNotEmpty()) spans += NoteSpan(piece, bold)
        bold = !bold
    }
    return spans
}

/** O texto sem nenhuma marcação, para leitores de tela e para testes. */
fun notePlainText(text: String): String = noteSpans(text).joinToString("") { it.text }
