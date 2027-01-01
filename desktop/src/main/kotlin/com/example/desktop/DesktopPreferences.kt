package com.example.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.keyboard.KeyboardTheme
import com.example.ui.theme.AppMode
import com.example.ui.theme.AppStyle
import com.example.ui.theme.EducAccent
import com.example.ui.theme.TextSize
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.util.Properties

/** O que a pessoa escolheu na apresentação e em Ajustes. Fica ao lado da biblioteca, em `preferencias.properties`. */
class DesktopPreferences(private val dataDir: Path) {
    private val file = dataDir.resolve("preferencias.properties")
    private val values = Properties().apply {
        if (Files.isRegularFile(file)) runCatching { Files.newBufferedReader(file).use { load(it) } }
    }

    var welcomeDone by flag("apresentacao_concluida")
    var overdueNotice by flag("aviso_atrasos")
    var dailyCopy by flag("copia_diaria")
    var updateCheck by flag("procurar_atualizacao")
    /** A fila de lombadas no alto do Acervo está recolhida. */
    var spinesHidden by flag("fila_acervo_recolhida")

    private var bankCard by mutableStateOf(values.getProperty("carteirinha_cartao") == "sim")
    /** O tamanho da carteirinha escolhido da última vez. Se não der para gravar, vale até fechar o programa. */
    var cardFormat: com.example.print.CardFormat
        get() = if (bankCard) com.example.print.CardFormat.BANK else com.example.print.CardFormat.TICKET
        set(value) {
            bankCard = value == com.example.print.CardFormat.BANK
            runCatching { store("carteirinha_cartao", if (bankCard) "sim" else "nao") }
        }

    /** Não procurar na internet o resumo de um livro que não tem um. */
    var summarySearchOff by flag("resumos_sem_busca")
    /** Ao emprestar, não abrir a etiqueta para imprimir. */
    var loanLabelOff by flag("etiqueta_emprestimo_desligada")
    /** A primeira etiqueta livre da folha adesiva, a partir de 0. Se não der para gravar, a próxima folha começa do mesmo lugar. */
    var labelStart: Int
        get() = values.getProperty("etiqueta_posicao")?.toIntOrNull()?.takeIf { it in 0 until com.example.print.SheetKind.LABELS.perPage } ?: 0
        set(value) { runCatching { store("etiqueta_posicao", value.toString()) } }
    /** Quantos livros estavam sem capa quando a pessoa fechou o aviso das capas. */
    var coversDismissed: Int
        get() = values.getProperty("capas_dispensadas")?.toIntOrNull() ?: 0
        set(value) { runCatching { store("capas_dispensadas", value.toString()) } }

    /** Última versão cujas novidades a pessoa já viu (ver [DesktopNews]). */
    var lastSeenNews: String?
        get() = values.getProperty("novidades_vistas")
        set(value) { if (value != null) store("novidades_vistas", value) }

    /** Hash da senha que tira do modo balcão; null se ainda não foi criada. */
    var deskPin: String?
        get() = values.getProperty("balcao_senha")
        set(value) { if (value != null) store("balcao_senha", value) }

    /** Erros seguidos na senha do balcão, para reabrir o programa não dar tentativas novas. Se não der para gravar, vale até fechar. */
    var deskPinMistakes: Int
        get() = values.getProperty("balcao_erros")?.toIntOrNull() ?: 0
        set(value) { runCatching { store("balcao_erros", value.toString()) } }

    private var deskState by mutableStateOf(values.getProperty("balcao_aberto") == "sim")

    /**
     * Modo balcão aberto. Fica gravado: fechar o programa não sai dele. Para abrir, precisa ter gravado; para
     * sair, vale na hora mesmo que o disco recuse, senão a pessoa certa ficaria presa.
     */
    var deskMode: Boolean
        get() = deskState
        set(value) {
            val saved = runCatching { store("balcao_aberto", if (value) "sim" else "nao") }
            if (value) saved.onFailure { values.setProperty("balcao_aberto", "nao"); throw it }
            deskState = value
        }

    private var keyboardState by mutableStateOf(runCatching { KeyboardTheme.valueOf(values.getProperty("teclado")) }.getOrDefault(KeyboardTheme.SISTEMA))
    var keyboard: KeyboardTheme
        get() = keyboardState
        set(value) { store("teclado", value.name); keyboardState = value }

    /** Datas dos bimestres do relatório em PDF, no formato de [com.example.tools.Terms.encode]. */
    private var termsState by mutableStateOf(com.example.tools.Terms.decode(values.getProperty("bimestres")))
    var terms: List<com.example.tools.Term>
        get() = termsState
        set(value) { store("bimestres", com.example.tools.Terms.encode(value)); termsState = value }

    /** Até a 1.9.0, o inventário ficava aqui. Entrega o que houver a [adopt] e só depois o tira daqui. */
    fun moveInventory(adopt: (com.example.tools.InventoryState) -> Unit) {
        val old = values.getProperty("inventario") ?: return
        com.example.tools.InventoryState.decode(old)?.let(adopt)
        values.remove("inventario")
        write()
    }

    var reduceTransparency by flag("sem_transparencia")
    var style by choice("estilo", AppStyle.VIDRO) { AppStyle.valueOf(it) }
    var mode by choice("modo", AppMode.SISTEMA) { AppMode.valueOf(it) }
    var accent by choice("cor", EducAccent.VERDE) { EducAccent.valueOf(it) }
    var textSize by choice("tamanho_letra", TextSize.DEFAULT) { TextSize.valueOf(it) }

    private fun <T : Enum<T>> choice(key: String, default: T, parse: (String) -> T) = object : kotlin.properties.ReadWriteProperty<Any?, T> {
        private var state by mutableStateOf(runCatching { parse(values.getProperty(key)) }.getOrDefault(default))
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = state
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: T) { store(key, value.name); state = value }
    }

    private fun store(key: String, value: String) {
        values.setProperty(key, value)
        write()
    }

    private fun write() {
        Files.createDirectories(dataDir)
        val staging = dataDir.resolve("preferencias.tmp")
        Files.newBufferedWriter(staging).use { values.store(it, null) }
        Files.move(staging, file, StandardCopyOption.REPLACE_EXISTING)
    }

    private fun flag(key: String) = object : kotlin.properties.ReadWriteProperty<Any?, Boolean> {
        private var state by mutableStateOf(values.getProperty(key) == "sim")
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = state
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Boolean) {
            store(key, if (value) "sim" else "nao")
            state = value
        }
    }
}

/**
 * Cópia diária da biblioteca na pasta `copias`, guardando as mais recentes. O conteúdo é o do .json, cifrado
 * com a chave deste computador ([LibraryStore.sealedCopy]); abre em *Importar cópia* aqui mesmo.
 */
object DailyCopies {
    const val KEEP = 7
    private val pattern = Regex("biblioteca-\\d{4}-\\d{2}-\\d{2}\\.json")

    fun folder(dataDir: Path): Path = dataDir.resolve("copias")

    /** As cópias que existem, só as com o nome que ela mesma usa. */
    fun existing(folder: Path): List<Path> =
        if (!Files.isDirectory(folder)) emptyList() else Files.list(folder).use { f -> f.filter { pattern.matches(it.fileName.toString()) }.toList() }

    /** Devolve true se criou a cópia de hoje. Só apaga arquivos que têm exatamente o nome que ela mesma usa. */
    fun run(dataDir: Path, content: ByteArray, today: LocalDate = LocalDate.now()): Boolean {
        val folder = Files.createDirectories(folder(dataDir))
        val target = folder.resolve("biblioteca-$today.json")
        if (Files.exists(target)) return false
        val staging = folder.resolve("copia.tmp")
        Files.write(staging, content)
        Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING)
        Files.list(folder).use { files ->
            files.filter { pattern.matches(it.fileName.toString()) }.toList()
        }.sortedByDescending { it.fileName.toString() }.drop(KEEP).forEach { Files.deleteIfExists(it) }
        return true
    }
}
