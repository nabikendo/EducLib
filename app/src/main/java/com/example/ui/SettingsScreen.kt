package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBackIos
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AppShortcut
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TableView
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Backup
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.EducSwitch
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOutline
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.LibrarySurface
import com.example.ui.theme.LibrarySurfaceAlt

private fun Context.activityOrNull(): Activity? {
    var cur = this
    while (cur is ContextWrapper) {
        if (cur is Activity) return cur
        cur = cur.baseContext
    }
    return null
}

/** Os assuntos de Ajustes, na ordem da tela. [about] diz o que há dentro de cada um. */
internal enum class SettingsTopic(val title: String, val about: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    BIBLIOTECA("Biblioteca", "Relatórios, inventário e baixas", Icons.Outlined.LocalLibrary),
    EMPRESTIMOS("Empréstimos", "Prazos, dias sem aula e balcão", Icons.Outlined.Timer),
    APARENCIA("Aparência", "Tema, teclado, ícone e acessibilidade", Icons.Outlined.Palette),
    DADOS("Segurança e dados", "Cópias, sincronização e planilha", Icons.Outlined.Lock),
    AJUDA("Aparelho e ajuda", "Busca, economia, sons e diagnóstico", Icons.Outlined.PhoneAndroid),
    SOBRE("Sobre", "Atualizações, novidades e privacidade", Icons.Outlined.Info)
}

internal enum class SettingsPage(val topic: SettingsTopic, val title: String) {
    RELATORIOS(SettingsTopic.BIBLIOTECA, "Relatórios"), INVENTARIO(SettingsTopic.BIBLIOTECA, "Inventário"), BAIXAS(SettingsTopic.BIBLIOTECA, "Baixas"),
    CONSULTA(SettingsTopic.BIBLIOTECA, "Consulta pelo celular"), ANO(SettingsTopic.BIBLIOTECA, "Virada de ano"),
    PRAZOS(SettingsTopic.EMPRESTIMOS, "Prazos, limite e bloqueio"), CALENDARIO(SettingsTopic.EMPRESTIMOS, "Dias sem aula"),
    APARENCIA(SettingsTopic.APARENCIA, "Tema"), TECLADO(SettingsTopic.APARENCIA, "Teclado"), ICONE(SettingsTopic.APARENCIA, "Ícone do app"),
    ACESSIBILIDADE(SettingsTopic.APARENCIA, "Acessibilidade"), IDIOMA(SettingsTopic.APARENCIA, "Idioma / Language"), ORIENTACAO(SettingsTopic.APARENCIA, "Orientação"),
    SEGURANCA(SettingsTopic.DADOS, "Bloqueio do app"), PERMISSOES(SettingsTopic.DADOS, "Permissões"), BACKUP(SettingsTopic.DADOS, "Cópia de segurança"),
    SINCRONIZAR(SettingsTopic.DADOS, "Sincronizar com o computador"), IMPORTAR(SettingsTopic.DADOS, "Importar planilha"),
    APARELHO(SettingsTopic.AJUDA, "Economia, tela e sons"), DIAGNOSTICO(SettingsTopic.AJUDA, "Diagnóstico e relato"),
    ATUALIZACAO(SettingsTopic.SOBRE, "Atualizações"), SOBRE(SettingsTopic.SOBRE, "Sobre o EducLib"), PRIVACIDADE(SettingsTopic.SOBRE, "Privacidade")
}

/** Um lugar de Ajustes que a busca global encontra: uma tela, ou uma linha dentro de um assunto. */
internal class SettingsPlace(val label: String, val topic: SettingsTopic, val page: SettingsPage? = null, val tabletOnly: Boolean = false)

internal val settingsPlaces: List<SettingsPlace> = SettingsPage.entries.map { SettingsPlace(it.title, it.topic, it) } + listOf(
    SettingsPlace("Buscar resumos na internet", SettingsTopic.BIBLIOTECA), SettingsPlace("Modo balcão", SettingsTopic.EMPRESTIMOS), SettingsPlace("Lembretes de devolução", SettingsTopic.EMPRESTIMOS),
    SettingsPlace("Exportar acervo (CSV)", SettingsTopic.DADOS), SettingsPlace("Novidades desta versão", SettingsTopic.SOBRE),
    SettingsPlace("Menu do tablet", SettingsTopic.APARENCIA, tabletOnly = true)
) + SettingsTopic.entries.filter { t -> SettingsPage.entries.none { it.title == t.title } }.map { SettingsPlace(it.title, it) }

/** O lugar que alguém de fora pediu para abrir; a tela de Ajustes o consome. */
internal object SettingsLink { var place by mutableStateOf<SettingsPlace?>(null) }

private val orientationLabels = listOf(
    "sensor" to "Automática",
    "portrait" to "Vertical",
    "landscape" to "Horizontal"
)

/**
 * Ajustes no formato do iOS: a tela principal traz só os assuntos. Cada um abre os itens dele, e cada
 * item abre uma tela só com o que importa. No tablet, os assuntos ficam à esquerda e o resto à direita;
 * no celular, uma tela empilha sobre a outra.
 */
@Composable
fun SettingsTab(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val activity = remember(context) { context.activityOrNull() }

    // --- estado e seletores de arquivo (a lógica é a mesma de antes; só a tela mudou) ---
    var returnRemindersEnabled by remember {
        mutableStateOf(com.example.reminders.LoanReminderSettings.isEnabled(context))
    }
    var reminderMinute by remember { mutableStateOf(com.example.reminders.LoanReminderSettings.minuteOfDay(context)) }
    var choosingReminderTime by rememberSaveable { mutableStateOf(false) }
    if (choosingReminderTime) ReminderTimeDialog(
        minuteOfDay = reminderMinute,
        onDismiss = { choosingReminderTime = false },
        onChoose = { minute ->
            choosingReminderTime = false
            reminderMinute = minute
            com.example.reminders.LoanReminderSettings.setMinuteOfDay(context, minute)
        }
    )
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            com.example.reminders.LoanReminderSettings.setEnabled(context, true)
            returnRemindersEnabled = true
            Toast.makeText(context, "Lembretes diários ativados.", Toast.LENGTH_SHORT).show()
        } else {
            returnRemindersEnabled = false
            Toast.makeText(context, "Permissão não concedida. Os lembretes ficaram desativados.", Toast.LENGTH_LONG).show()
        }
    }
    val toggleReminders: (Boolean) -> Unit = { wantEnabled ->
        if (!wantEnabled) {
            com.example.reminders.LoanReminderSettings.setEnabled(context, false)
            returnRemindersEnabled = false
            Toast.makeText(context, "Lembretes desativados.", Toast.LENGTH_SHORT).show()
        } else if (
            android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            com.example.reminders.LoanReminderSettings.setEnabled(context, true)
            returnRemindersEnabled = true
            Toast.makeText(context, "Lembretes diários ativados.", Toast.LENGTH_SHORT).show()
        }
    }

    var pendingImport by remember { mutableStateOf<Pair<ImportSource, ImportPreview>?>(null) }
    var isImporting by remember { mutableStateOf(false) }
    var missingPhotos by remember { mutableStateOf<List<com.example.data.PortableMediaBackup.MissingPhoto>>(emptyList()) }
    var saveWithoutMissing by remember { mutableStateOf<(() -> Unit)?>(null) }
    var allowMissingPhotos by remember { mutableStateOf(false) }
    var askingNewPassword by remember { mutableStateOf(false) }
    // A senha fica só na memória, e só até o arquivo ser gravado.
    var newBackupPassword by remember { mutableStateOf<String?>(null) }
    var sealedBackup by remember { mutableStateOf<Uri?>(null) }
    var unsealProblem by remember { mutableStateOf<String?>(null) }
    var workingOnBackup by remember { mutableStateOf(false) }
    // Apaga a versão aberta de uma cópia protegida assim que ela deixa de ser necessária. Só o temporário
    // do app: alguns gerenciadores de arquivos entregam a cópia da pessoa também como file://.
    fun forgetImport(source: ImportSource) {
        (source as? ImportSource.Zip)?.uri?.takeIf { it.scheme == "file" }?.path?.let { com.example.data.BackupManager.forgetTemporary(context, java.io.File(it)) }
        pendingImport = null
    }
    fun openImport(source: ImportSource) {
        workingOnBackup = true
        viewModel.previewImport(context, source) { preview, problem ->
            workingOnBackup = false
            if (preview != null) pendingImport = source to preview else {
                forgetImport(source)
                Toast.makeText(context, problem ?: "Este arquivo não é uma cópia compatível.", Toast.LENGTH_LONG).show()
            }
        }
    }
    // Confere as fotos antes de escolher onde salvar, para perguntar o que fazer com as que faltam.
    fun checkPhotosThen(save: () -> Unit) {
        workingOnBackup = true
        allowMissingPhotos = false
        viewModel.findMissingPhotos(context) { missing ->
            workingOnBackup = false
            if (missing.isEmpty()) save() else { missingPhotos = missing; saveWithoutMissing = { allowMissingPhotos = true; save() } }
        }
    }
    fun savedMessage(missing: Int?, saved: String, problem: String?) = when {
        missing == null -> "A cópia não foi salva. ${problem.orEmpty()}"
        missing == 0 -> saved
        else -> "Cópia parcial salva, sem ${if (missing == 1) "1 foto" else "$missing fotos"}."
    }
    val exportProtectedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val password = newBackupPassword
        newBackupPassword = null
        if (uri != null && password == null) {
            Toast.makeText(context, "A cópia não foi gravada. Crie a senha de novo.", Toast.LENGTH_LONG).show()
        } else if (uri != null && password != null) {
            workingOnBackup = true
            viewModel.exportProtectedBackup(context, uri, password, allowMissingPhotos) { missing, reason ->
                workingOnBackup = false
                Toast.makeText(context, savedMessage(missing, "Cópia protegida salva.", reason), Toast.LENGTH_LONG).show()
            }
        }
    }

    val exportPortableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.exportPortableBackup(context, uri, allowMissingPhotos) { missing, problem ->
            Toast.makeText(context, savedMessage(missing, "Cópia com fotos salva. Guarde-a em local privado: ela tem dados e imagens de leitores.", problem), Toast.LENGTH_LONG).show()
        }
    }
    val selectBackupFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            // Um botão só para restaurar: o começo do arquivo diz que tipo de cópia é.
            val start = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input -> ByteArray(4).also { input.read(it) } }
            }.getOrNull()
            if (start != null && com.example.data.BackupCrypto.isEncrypted(start)) {
                unsealProblem = null
                sealedBackup = uri
                return@rememberLauncherForActivityResult
            }
            if (start != null && start[0] == 'P'.code.toByte() && start[1] == 'K'.code.toByte()) {
                openImport(ImportSource.Zip(uri))
                return@rememberLauncherForActivityResult
            }
            try {
                val inputAsString = com.example.data.BackupManager.readText(context, uri)
                if (inputAsString.isNullOrBlank()) {
                    Toast.makeText(context, "O arquivo está vazio ou não pôde ser lido.", Toast.LENGTH_LONG).show()
                } else {
                    openImport(ImportSource.Json(inputAsString))
                }
            } catch (e: IllegalArgumentException) {
                Toast.makeText(context, e.message ?: "O arquivo é grande demais para importar.", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Erro ao abrir arquivo.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportBackupToJson { json, problem ->
                try {
                    if (json == null) error(problem ?: "Não foi possível preparar os dados da biblioteca.")
                    val output = context.contentResolver.openOutputStream(uri)
                        ?: error("O local escolhido não permite salvar o arquivo.")
                    output.use { it.write(json) }
                    Toast.makeText(context, "Cópia de segurança salva.", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, e.message ?: "Erro ao salvar a cópia.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val saveSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(SettingsBackup.encode(SettingsBackup.currentValues(context)).toByteArray())
                } != null
            }.getOrDefault(false)
            Toast.makeText(
                context,
                if (ok) "Configurações salvas (sem dados da biblioteca)." else "Não foi possível salvar as configurações.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    val restoreSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val values = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { SettingsBackup.decode(it) }
            if (values == null) {
                Toast.makeText(context, "Este arquivo não é uma cópia de configurações do EducLib.", Toast.LENGTH_LONG).show()
            } else {
                val applied = SettingsBackup.apply(context, values)
                Toast.makeText(context, "$applied configurações restauradas.", Toast.LENGTH_LONG).show()
                // Letra e idioma valem ao recriar a tela.
                activity?.recreate()
            }
        }
    }

    /** O que entrou na última importação, ou por que não entrou. */
    var importNote by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val importScope = rememberCoroutineScope()
    val selectCsvFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            importNote = null
            importScope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { readSpreadsheet(context, uri) }
                    .onFailure { importNote = false to (it.message ?: "Não foi possível abrir a planilha.") }
                    .onSuccess { sheets ->
                        viewModel.importBooks(context, sheets) { plan ->
                            importNote = when {
                                plan == null -> false to "Não foi possível gravar os livros. Nada foi alterado."
                                plan.isEmpty -> false to plan.summary()
                                else -> true to plan.summary()
                            }
                        }
                    }
            }
        }
    }

    // --- valores mostrados na lista ---
    val studentLimit by viewModel.studentLimit.collectAsStateWithLifecycle()
    val overdueBlockDays by viewModel.overdueBlockDays.collectAsStateWithLifecycle()
    val studentDays by viewModel.studentLoanDays.collectAsStateWithLifecycle()
    val teacherDays by viewModel.teacherLoanDays.collectAsStateWithLifecycle()
    var iconChoice by remember { mutableStateOf(AppIconChoices.atual(context)) }
    var orientation by rememberSaveable {
        mutableStateOf(
            when (activity?.requestedOrientation) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> "portrait"
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> "landscape"
                else -> "sensor"
            }
        )
    }
    var topicName by rememberSaveable { mutableStateOf<String?>(null) }
    /** As telas abertas dentro do assunto, da primeira à que está à vista: "Sobre o EducLib" abre também "Privacidade". */
    var pageNames by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val topic = topicName?.let { runCatching { SettingsTopic.valueOf(it) }.getOrNull() }
    val pages = pageNames.mapNotNull { runCatching { SettingsPage.valueOf(it) }.getOrNull() }
    val openPage: (SettingsPage) -> Unit = { pageNames = pageNames + it.name }
    val link = SettingsLink.place
    androidx.compose.runtime.LaunchedEffect(link) {
        if (link != null) { topicName = link.topic.name; pageNames = listOfNotNull(link.page?.name); SettingsLink.place = null }
    }

    // "Novidades desta versão": o mesmo texto que aparece uma vez depois de atualizar.
    var showNews by rememberSaveable { mutableStateOf(false) }
    if (showNews) {
        val installedNotes = remember(context) { WhatsNew.installed(context) }
        if (installedNotes != null) {
            WhatsNewDialog(listOf(installedNotes)) { showNews = false }
        } else {
            androidx.compose.runtime.LaunchedEffect(Unit) {
                Toast.makeText(context, "Esta versão não tem novidades registradas.", Toast.LENGTH_SHORT).show()
                showNews = false
            }
        }
    }

    var openingDesk by remember { mutableStateOf(false) }
    if (openingDesk) DeskModeStartDialog(viewModel) { openingDesk = false }

    val records by viewModel.records.collectAsStateWithLifecycle()
    val catalogOpen by viewModel.openCatalog.collectAsStateWithLifecycle()

    val topicList: @Composable (SettingsTopic?) -> Unit = { current ->
        SettingsGroup {
            SettingsTopic.entries.forEachIndexed { n, t ->
                if (n > 0) SettingsDivider()
                SettingsRow(
                    icon = t.icon, title = t.title, subtitle = t.about, selected = t == current, modifier = Modifier.testTag("ajustes_${t.name.lowercase()}"),
                    onClick = { topicName = t.name; pageNames = emptyList() }
                )
            }
        }
    }

    val topicItems: @Composable (SettingsTopic) -> Unit = { current ->
        when (current) {
            SettingsTopic.BIBLIOTECA -> SettingsGroup {
                SettingsRow(icon = Icons.Outlined.BarChart, title = "Relatórios", onClick = { openPage(SettingsPage.RELATORIOS) })
                SettingsDivider()
                SettingsRow(icon = Icons.Outlined.Checklist, title = "Inventário", onClick = { openPage(SettingsPage.INVENTARIO) })
                SettingsDivider()
                SettingsRow(icon = Icons.Outlined.RemoveCircleOutline, title = "Baixas", subtitle = "Perdidos, danificados e doados", onClick = { openPage(SettingsPage.BAIXAS) })
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.QrCode2, title = "Consulta pelo celular", subtitle = "O aluno procura livros por um QR code", value = if (catalogOpen != null) "Ligada" else null, onClick = { openPage(SettingsPage.CONSULTA) }
                )
                SettingsDivider()
                SettingsRow(icon = Icons.Outlined.School, title = "Virada de ano", onClick = { openPage(SettingsPage.ANO) })
                SettingsDivider()
                SettingsRow(
                    icon = Icons.AutoMirrored.Outlined.Notes, title = "Buscar resumos na internet", subtitle = "Ao abrir um livro que não tem um. Vai só o título e o autor",
                    trailing = { EducSwitch(checked = AppPrefs.findSummaries, onCheckedChange = { AppPrefs.setFindSummaries(context, it) }) },
                    modifier = Modifier.clickable { AppPrefs.setFindSummaries(context, !AppPrefs.findSummaries) }.testTag("buscar_resumos")
                )
            }
            SettingsTopic.EMPRESTIMOS -> SettingsGroup {
                SettingsRow(
                    icon = Icons.Outlined.Timer,
                    title = "Prazos, limite e bloqueio",
                    value = "$studentDays e $teacherDays dias",
                    onClick = { openPage(SettingsPage.PRAZOS) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.EventBusy,
                    title = "Dias sem aula",
                    value = if (records.rule.on) "O prazo pula" else "Desligado",
                    onClick = { openPage(SettingsPage.CALENDARIO) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Storefront,
                    title = "Modo balcão",
                    subtitle = "Só empréstimo e devolução, para um monitor",
                    showChevron = false,
                    onClick = { openingDesk = true }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Notifications,
                    title = "Lembretes de devolução",
                    subtitle = "Resumo diário do que vence e do que atrasou",
                    trailing = { EducSwitch(checked = returnRemindersEnabled, onCheckedChange = toggleReminders) },
                    modifier = Modifier.clickable { toggleReminders(!returnRemindersEnabled) }
                )
                if (returnRemindersEnabled) {
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.Schedule,
                        title = "Horário do lembrete",
                        value = com.example.reminders.reminderTimeLabel(reminderMinute),
                        onClick = { choosingReminderTime = true }
                    )
                }
            }
            SettingsTopic.APARENCIA -> Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Palette,
                        title = "Tema",
                        value = com.example.ui.theme.Appearance.style.label,
                        onClick = { openPage(SettingsPage.APARENCIA) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.Keyboard,
                        title = "Teclado",
                        value = KeyboardSettings.theme.label,
                        onClick = { openPage(SettingsPage.TECLADO) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.AppShortcut,
                        title = "Ícone do app",
                        value = iconChoice.titulo,
                        onClick = { openPage(SettingsPage.ICONE) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.Accessibility,
                        title = "Acessibilidade",
                        subtitle = "Letra, movimento e transparência",
                        onClick = { openPage(SettingsPage.ACESSIBILIDADE) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.Language,
                        title = "Idioma / Language",
                        value = AppPrefs.language.label,
                        onClick = { openPage(SettingsPage.IDIOMA) }
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.ScreenRotation,
                        title = "Orientação",
                        value = orientationLabels.first { it.first == orientation }.second,
                        onClick = { openPage(SettingsPage.ORIENTACAO) }
                    )
                }
                if (menuHasTwoPlaces()) MenuPlaceGroup()
            }
            SettingsTopic.DADOS -> SettingsGroup(
                footer = "Tudo fica neste aparelho, sem conta e sem nuvem. A sincronização vai direto ao computador pelo Wi-Fi."
            ) {
                SettingsRow(
                    icon = Icons.Outlined.Lock,
                    title = "Bloqueio do app",
                    value = if (com.example.security.AppLock.enabled) "Ligado" else "Desligado",
                    onClick = { openPage(SettingsPage.SEGURANCA) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Shield,
                    title = "Permissões",
                    subtitle = "Para que cada uma serve, e o estado dela",
                    onClick = { openPage(SettingsPage.PERMISSOES) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Backup,
                    title = "Cópia de segurança",
                    onClick = { openPage(SettingsPage.BACKUP) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Sync,
                    title = "Sincronizar com o computador",
                    onClick = { openPage(SettingsPage.SINCRONIZAR) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Upload,
                    title = "Importar planilha",
                    subtitle = "Acervo e capas que faltam",
                    onClick = { openPage(SettingsPage.IMPORTAR) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.TableView,
                    title = "Exportar acervo (CSV)",
                    showChevron = false,
                    onClick = {
                        val intent = viewModel.getShareBooksCsvIntent(context)
                        if (intent != null) {
                            context.startActivity(Intent.createChooser(intent, "Compartilhar acervo em CSV"))
                        } else {
                            Toast.makeText(context, "Erro ao gerar arquivo CSV.", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
            SettingsTopic.AJUDA -> SettingsGroup {
                SettingsRow(
                    icon = Icons.Outlined.Search,
                    title = "Busca global",
                    subtitle = "Livros, leitores e ajustes num lugar só",
                    showChevron = false,
                    onClick = { GlobalSearch.open = true }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.BatterySaver,
                    title = "Economia, tela e sons",
                    subtitle = "Modo economia, 90/120 Hz, sons e vibração",
                    onClick = { openPage(SettingsPage.APARELHO) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.BugReport,
                    title = "Diagnóstico e relato",
                    subtitle = "Sem dados de leitores",
                    onClick = { openPage(SettingsPage.DIAGNOSTICO) }
                )
            }
            SettingsTopic.SOBRE -> SettingsGroup {
                SettingsRow(
                    icon = Icons.Outlined.SystemUpdate,
                    title = "Atualizações",
                    value = "Versão ${com.example.BuildConfig.VERSION_NAME}",
                    onClick = { openPage(SettingsPage.ATUALIZACAO) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.NewReleases,
                    title = "Novidades desta versão",
                    showChevron = false,
                    onClick = { showNews = true }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Info,
                    title = "Sobre o EducLib",
                    subtitle = "Versão, GitHub, compartilhar e licenças",
                    onClick = { openPage(SettingsPage.SOBRE) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Favorite,
                    title = "Agradecimentos e licenças",
                    onClick = { openPage(SettingsPage.SOBRE) }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Lock,
                    title = "Privacidade",
                    onClick = { openPage(SettingsPage.PRIVACIDADE) }
                )
            }
        }
    }

    val detail: @Composable (SettingsPage) -> Unit = { current ->
        when (current) {
            SettingsPage.RELATORIOS -> ReportsPage(viewModel)
            SettingsPage.INVENTARIO -> InventoryPage(viewModel)
            SettingsPage.BAIXAS -> WriteOffsPage(viewModel)
            SettingsPage.CONSULTA -> CatalogPage(viewModel)
            SettingsPage.CALENDARIO -> SchoolCalendarPage(viewModel)
            SettingsPage.ANO -> SchoolYearPage(viewModel)
            SettingsPage.PRAZOS -> LoanTermsPage(
                studentDays = studentDays,
                teacherDays = teacherDays,
                onStudentDays = { viewModel.setStudentLoanDays(it) },
                onTeacherDays = { viewModel.setTeacherLoanDays(it) },
                limit = studentLimit,
                onLimit = { viewModel.setStudentLimit(it) },
                overdueBlockDays = overdueBlockDays,
                onOverdueBlockDays = { viewModel.setOverdueBlockDays(it) }
            )
            SettingsPage.ICONE -> AppIconGallery(selected = iconChoice) { choice ->
                AppIconChoices.escolher(context, choice)
                iconChoice = choice
            }
            SettingsPage.ORIENTACAO -> OrientationPage(selected = orientation) { key ->
                orientation = key
                activity?.requestedOrientation = when (key) {
                    "portrait" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    "landscape" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    else -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                }
            }
            SettingsPage.BACKUP -> BackupPage(
                onSave = { saveBackupLauncher.launch("EducLib_backup_v2.json") },
                onShare = {
                    viewModel.getShareBackupIntent(context) { intent, problem ->
                        if (intent != null) {
                            context.startActivity(Intent.createChooser(intent, "Compartilhar cópia de segurança"))
                        } else {
                            Toast.makeText(context, problem ?: "Não foi possível preparar a cópia.", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onSavePortable = { checkPhotosThen { exportPortableLauncher.launch("EducLib_com_fotos.edulib.zip") } },
                onSaveProtected = { checkPhotosThen { askingNewPassword = true } },
                onRestore = { selectBackupFileLauncher.launch("*/*") },
                onSaveSettings = { saveSettingsLauncher.launch("educlib-configuracoes.txt") },
                onRestoreSettings = { restoreSettingsLauncher.launch("text/plain") },
                working = workingOnBackup
            )
            SettingsPage.SINCRONIZAR -> SyncPage(viewModel)
            SettingsPage.IMPORTAR -> ImportPage(viewModel, importNote, onPick = { selectCsvFileLauncher.launch("*/*") })
            SettingsPage.APARENCIA -> ThemePage()
            SettingsPage.TECLADO -> KeyboardPage()
            SettingsPage.SEGURANCA -> SecurityPage()
            SettingsPage.ATUALIZACAO -> UpdatePage()
            SettingsPage.SOBRE -> AboutPage(
                onPrivacy = { openPage(SettingsPage.PRIVACIDADE) },
                onFeedback = { openPage(SettingsPage.DIAGNOSTICO) }
            )
            SettingsPage.PRIVACIDADE -> PrivacyPage()
            SettingsPage.PERMISSOES -> PermissionsPage()
            SettingsPage.ACESSIBILIDADE -> AccessibilityPage()
            SettingsPage.APARELHO -> DevicePage()
            SettingsPage.DIAGNOSTICO -> DiagnosticsPage(viewModel)
            SettingsPage.IDIOMA -> LanguagePage()
        }
    }

    /** O que está à vista num assunto: os itens dele ou a tela aberta por último. [toTopics] volta à lista de assuntos, no celular. */
    val shown: @Composable (SettingsTopic, (() -> Unit)?) -> Unit = { current, toTopics ->
        val back = if (pages.isEmpty()) toTopics else ({ pageNames = pages.dropLast(1).map { it.name } })
        if (back != null) BackHandler(onBack = back)
        DetailTitle(
            title = pages.lastOrNull()?.title ?: current.title, onBack = back,
            backTo = when (pages.size) { 0 -> "Ajustes"; 1 -> current.title; else -> pages[pages.size - 2].title }
        )
        pages.lastOrNull()?.let { detail(it) } ?: topicItems(current)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val splitView = maxWidth >= 840.dp
        if (splitView) {
            val current = topic ?: SettingsTopic.BIBLIOTECA
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .width(400.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = barRoom())
                ) {
                    ScreenHeader(title = "Ajustes", modifier = Modifier.padding(bottom = 16.dp))
                    topicList(current)
                }
                // Cada tela começa do alto, em vez de herdar a rolagem da anterior.
                androidx.compose.runtime.key(current, pages) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 20.dp, top = 20.dp, bottom = barRoom())
                    ) { shown(current, null) }
                }
            }
        } else androidx.compose.runtime.key(topic, pages) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = if (topic == null) 20.dp else 12.dp, bottom = barRoom())
            ) {
                if (topic == null) {
                    ScreenHeader(title = "Ajustes", modifier = Modifier.padding(bottom = 16.dp))
                    topicList(null)
                } else shown(topic) { topicName = null }
            }
        }
    }

    // --- diálogos de cópia e importação ---
    if (askingNewPassword) NewPasswordDialog(
        onDismiss = { askingNewPassword = false },
        onConfirm = { password ->
            askingNewPassword = false
            newBackupPassword = password
            val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
            exportProtectedLauncher.launch("EducLib_$day.educlib")
        }
    )
    sealedBackup?.let { uri ->
        OpenPasswordDialog(
            working = workingOnBackup,
            problem = unsealProblem,
            onDismiss = { if (!workingOnBackup) sealedBackup = null },
            onConfirm = { password ->
                workingOnBackup = true
                unsealProblem = null
                viewModel.openProtectedBackup(context, uri, password) { file, reason ->
                    workingOnBackup = false
                    if (file != null) { sealedBackup = null; openImport(ImportSource.Zip(Uri.fromFile(file))) } else unsealProblem = reason
                }
            }
        )
    }
    saveWithoutMissing?.let { save ->
        MissingPhotosDialog(missingPhotos, onDismiss = { saveWithoutMissing = null }, onContinue = { saveWithoutMissing = null; save() })
    }
    pendingImport?.let { (source, preview) ->
        ImportDialog(
            preview = preview,
            working = isImporting,
            onDismiss = { forgetImport(source) },
            onConfirm = { replace, preferIncoming ->
                isImporting = true
                viewModel.importBackup(context, source, replace, preferIncoming) { success, problem ->
                    isImporting = false
                    forgetImport(source)
                    val message = when {
                        !success -> "Não foi possível importar. Os dados daqui não mudaram. ${problem.orEmpty()}"
                        replace -> "Dados substituídos pelos da cópia."
                        else -> "Cópia juntada aos dados daqui."
                    }
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        )
    }
}

@Composable
private fun KeyboardPage() {
    val context = LocalContext.current
    var sample by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        com.example.keyboard.KeyboardThemePicker(KeyboardSettings.theme) { KeyboardSettings.set(context, it) }
        EducField(label = "Experimente aqui", value = sample, onValueChange = { sample = it }, placeholder = "Toque e escreva")
        Text(
            "Vale só dentro do EducLib. O teclado de máquina não tem voz nem sugestões; segure uma vogal para ver os acentos. Nas senhas, continua valendo o do aparelho.",
            style = MaterialTheme.typography.bodySmall, color = LibraryMuted, modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

/** Atualização dentro do app: procura no GitHub, baixa, confere a assinatura e abre o instalador. */
@Composable
private fun UpdatePage() {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<AvailableRelease?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val installed = com.example.BuildConfig.VERSION_NAME

    // Na Play Store quem atualiza é a loja: sem procura no GitHub e sem instalar APK por fora.
    if (AppPrefs.updatesViaPlay(context)) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SettingsGroup(
                footer = "Esta cópia veio da Play Store, então as versões novas chegam pela própria loja, como nos outros apps. O EducLib não baixa nem instala nada por fora aqui."
            ) {
                SettingsRow(icon = Icons.Outlined.Info, title = "Versão instalada", value = installed)
                GroupDivider()
                SettingsRow(
                    icon = Icons.Outlined.SystemUpdate, title = "Atualizar pela Play Store",
                    subtitle = "Abre a página do EducLib na loja", showChevron = false,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${context.packageName}"))
                            )
                        }.onFailure {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}"))
                                )
                            }
                        }
                    }
                )
            }
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsGroup(
            footer = "O EducLib também procura sozinho, no máximo a cada 12 horas, quando há internet. A atualização vem das releases do GitHub e só é aceita se tiver a mesma assinatura do app instalado."
        ) {
            SettingsRow(icon = Icons.Outlined.Info, title = "Versão instalada", value = installed)
            GroupDivider()
            SettingsRow(
                icon = Icons.Outlined.SystemUpdate,
                title = when {
                    checking -> "Procurando…"
                    found != null -> "Versão ${found!!.versionName} disponível"
                    problem != null -> "Não foi possível procurar"
                    checked -> "Você está na versão mais recente"
                    else -> "Procurar atualização"
                },
                subtitle = when {
                    found != null && !downloading -> "Toque em Baixar e instalar"
                    checking -> null
                    // Depois de responder, a linha continua clicável: sem esta frase ninguém adivinha.
                    checked || problem != null -> "Toque para procurar de novo"
                    else -> null
                },
                showChevron = false,
                onClick = if (checking || downloading) null else ({
                    checking = true
                    problem = null
                    found = null
                    scope.launch {
                        when (val result = runCatching {
                            AppUpdateChecker.findUpdateResult(context, installed, force = true)
                        }.getOrElse { UpdateCheck.Failed(UPDATE_CHECK_OFFLINE_MESSAGE) }) {
                            is UpdateCheck.Found -> found = result.release
                            is UpdateCheck.Failed -> problem = result.message
                            UpdateCheck.UpToDate -> Unit
                        }
                        checking = false
                        checked = true
                    }
                }),
                trailing = if (checking) ({ EducLoading(size = 22.dp) }) else null
            )
        }
        found?.let { release ->
            Button(
                onClick = {
                    downloading = true
                    problem = null
                    scope.launch {
                        try {
                            val uri = AppUpdateChecker.downloadApk(context, release)
                            problem = launchInstaller(context, uri)
                        } catch (e: Exception) {
                            problem = e.message ?: "Erro ao baixar a atualização."
                        } finally {
                            downloading = false
                        }
                    }
                },
                enabled = !downloading,
                colors = ButtonDefaults.buttonColors(containerColor = LibraryForest),
                shape = EducShapes.control,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
            ) { Text(if (downloading) "Baixando…" else "Baixar e instalar ${release.versionName}") }
            if (downloading) DownloadLine()
        }
        problem?.let { EducNotice(text = it, danger = true) }
    }
}

/** Título da tela, com o botão de voltar que diz para onde ele vai ([backTo]), como na barra de navegação do iOS. */
@Composable
private fun DetailTitle(title: String, onBack: (() -> Unit)?, backTo: String) {
    Column(modifier = Modifier.padding(bottom = 16.dp)) {
        if (onBack != null) {
            Row(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clickable(onClickLabel = "Voltar", onClick = onBack)
                    .testTag("ajustes_voltar")
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBackIos,
                    contentDescription = null,
                    tint = LibraryForest,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(backTo, style = MaterialTheme.typography.bodyLarge, color = LibraryForest)
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = LibraryInk,
            modifier = Modifier.padding(top = if (onBack != null) 4.dp else 8.dp).semantics { heading() }
        )
    }
}

@Composable
private fun LoanTermsPage(
    studentDays: Long,
    teacherDays: Long,
    onStudentDays: (Long) -> Unit,
    onTeacherDays: (Long) -> Unit,
    limit: Int,
    onLimit: (Int) -> Unit,
    overdueBlockDays: Int,
    onOverdueBlockDays: (Int) -> Unit
) {
    Column {
    SettingsGroup(footer = "Usado como data de devolução sugerida em cada novo empréstimo.") {
        StepperRow(label = "Alunos", days = studentDays, onChange = onStudentDays)
        GroupDivider()
        StepperRow(label = "Professores", days = teacherDays, onChange = onTeacherDays)
    }
    Spacer(Modifier.height(20.dp))
    SettingsGroup(footer = "Conta os livros que o aluno já tem em casa. Professores não têm limite.") {
        StepperRow(
            label = "Limite por aluno", days = limit.toLong(), min = 0, max = 20, onChange = { onLimit(it.toInt()) },
            value = when (limit) { 0 -> "Sem limite"; 1 -> "1 livro"; else -> "$limit livros" }
        )
    }
    Spacer(Modifier.height(20.dp))
    SettingsGroup(
        footer = if (overdueBlockDays < 0) "Quem está com livro atrasado continua pegando livros. O bloqueio depois de uma devolução atrasada continua valendo."
        else "Quem está com um livro atrasado além disso não pega outro, nem entra na fila de reservas, até devolver. Vale para professores também."
    ) {
        StepperRow(
            label = "Bloquear com atraso", days = overdueBlockDays.toLong(),
            min = com.example.data.OVERDUE_BLOCK_OFF.toLong(), max = com.example.data.MAX_OVERDUE_BLOCK_DAYS.toLong(),
            onChange = { onOverdueBlockDays(it.toInt()) },
            value = com.example.data.overdueBlockLabel(overdueBlockDays)
        )
    }
    }
}

@Composable
private fun StepperRow(
    label: String, days: Long, onChange: (Long) -> Unit, min: Long = 1, max: Long = 90,
    value: String = if (days == 1L) "1 dia" else "$days dias"
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(start = 16.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = LibraryInk)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = LibraryMuted
            )
        }
        IconButton(
            onClick = { if (days > min) onChange(days - 1) },
            enabled = days > min,
            colors = IconButtonDefaults.iconButtonColors(containerColor = LibrarySurfaceAlt, contentColor = LibraryInk),
            modifier = Modifier.size(44.dp)
        ) { Icon(Icons.Outlined.Remove, contentDescription = "Diminuir: $label") }
        Spacer(Modifier.width(8.dp))
        IconButton(
            onClick = { if (days < max) onChange(days + 1) },
            enabled = days < max,
            colors = IconButtonDefaults.iconButtonColors(containerColor = LibrarySurfaceAlt, contentColor = LibraryInk),
            modifier = Modifier.size(44.dp)
        ) { Icon(Icons.Outlined.Add, contentDescription = "Aumentar: $label") }
    }
}

@Composable
private fun CheckRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
        }
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = "Selecionado", tint = LibraryForest)
        }
    }
}

@Composable
private fun OrientationPage(selected: String, onSelect: (String) -> Unit) {
    SettingsGroup(footer = "Em tablets, Horizontal aproveita melhor a largura da tela.") {
        orientationLabels.forEachIndexed { index, (key, label) ->
            if (index > 0) GroupDivider()
            CheckRow(label, null, key == selected) { onSelect(key) }
        }
    }
}

@Composable
private fun AutoCopyGroup() {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var enabled by remember { mutableStateOf(com.example.security.AutoCopy.isEnabled(context)) }
    var asking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    // Só na memória, entre digitar a senha e escolher a pasta.
    var password by remember { mutableStateOf<String?>(null) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val secret = password
        password = null
        if (uri != null && secret != null) {
            busy = true
            scope.launch {
                val problem = com.example.security.AutoCopy.enable(context.applicationContext, uri, secret)
                busy = false
                enabled = problem == null
                Toast.makeText(context, problem ?: "Pronto. A primeira cópia já foi salva.", Toast.LENGTH_LONG).show()
            }
        }
    }
    if (asking) NewPasswordDialog(onDismiss = { asking = false }, onConfirm = { asking = false; password = it; folder.launch(null) })
    val last = com.example.security.AutoCopy.lastSuccess(context)
    val problem = com.example.security.AutoCopy.lastProblem(context)
    SettingsGroup(
        title = "Toda semana",
        footer = "Salva sozinho uma cópia com senha na pasta que você escolher e guarda as ${com.example.security.AutoCopy.KEEP} mais recentes. Uma pasta sincronizada com a nuvem protege também contra a perda do aparelho."
    ) {
        SettingsRow(
            icon = Icons.Outlined.Lock,
            title = if (enabled) "Desligar a cópia semanal" else "Ligar a cópia semanal",
            subtitle = when {
                !enabled -> null
                problem != null -> "A última não foi salva: $problem"
                last != null -> "Última: " + java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.ROOT).format(java.util.Date(last)) +
                    when (val missing = com.example.security.AutoCopy.lastMissingPhotos(context)) {
                        0 -> ""
                        1 -> ", sem 1 foto que não pôde ser lida"
                        else -> ", sem $missing fotos que não puderam ser lidas"
                    }
                else -> null
            },
            showChevron = false,
            trailing = if (busy) ({ EducLoading() }) else null,
            onClick = if (busy) null else ({ if (enabled) { com.example.security.AutoCopy.disable(context); enabled = false } else asking = true })
        )
    }
}

@Composable
private fun BackupPage(
    onSaveProtected: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onSavePortable: () -> Unit,
    onRestore: () -> Unit,
    onSaveSettings: () -> Unit = {},
    onRestoreSettings: () -> Unit = {},
    working: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        SettingsGroup(footer = "Leva tudo, com as fotos, e só abre com a senha que você criar. Sem a senha não há como recuperar.") {
            SettingsRow(
                icon = Icons.Outlined.Lock,
                title = "Salvar cópia protegida",
                showChevron = false,
                onClick = if (working) null else onSaveProtected,
                trailing = if (working) ({ EducLoading() }) else null
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.FileUpload,
                title = "Importar uma cópia",
                showChevron = false,
                onClick = if (working) null else onRestore,
                modifier = Modifier.testTag("restore_backup_button")
            )
        }
        SettingsGroup(
            title = "Só as configurações",
            footer = "Tema, letra, teclado, lembretes, economia, idioma e ícone — sem nenhum dado da biblioteca. Serve para deixar outro aparelho do seu jeito."
        ) {
            SettingsRow(
                icon = Icons.Outlined.SaveAlt,
                title = "Salvar configurações",
                showChevron = false,
                onClick = onSaveSettings,
                modifier = Modifier.testTag("save_settings_button")
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.FileUpload,
                title = "Restaurar configurações",
                showChevron = false,
                onClick = onRestoreSettings,
                modifier = Modifier.testTag("restore_settings_button")
            )
        }
        AutoCopyGroup()
        SettingsGroup(
            title = "Sem senha",
            footer = "Quem tiver um destes arquivos lê nomes, turmas e telefones dos leitores."
        ) {
            SettingsRow(
                icon = Icons.Outlined.SaveAlt,
                title = "Salvar só os dados (.json)",
                showChevron = false,
                onClick = onSave,
                modifier = Modifier.testTag("save_backup_button")
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Share,
                title = "Compartilhar os dados (.json)",
                showChevron = false,
                onClick = onShare,
                modifier = Modifier.testTag("export_backup_button")
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Archive,
                title = "Salvar com fotos (.zip)",
                showChevron = false,
                onClick = onSavePortable
            )
        }
    }
}

/** O aviso das capas que faltam. Em Ajustes ([always]) aparece mesmo com poucos livros ou depois de fechado. */
@Composable
internal fun PhoneCoversCard(viewModel: LibraryViewModel, modifier: Modifier = Modifier, always: Boolean = false) {
    val context = LocalContext.current
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val run by viewModel.covers.collectAsStateWithLifecycle()
    val missing = remember(books) { books.count { it.photoPath.isNullOrBlank() } }
    if (run == null && missing == 0 || !always && !com.example.tools.offersCovers(missing, run, AppPrefs.coversDismissed)) return
    com.example.tools.MissingCoversCard(
        missing, run, onStart = { viewModel.fillCovers(context) }, onStop = { viewModel.stopCovers() }, onDismiss = { viewModel.dismissCovers(context) }.takeUnless { always && run == null }, modifier = modifier,
        note = if (com.example.network.CoverStore.freeOfCharge(context)) null else "Nos dados móveis, cada capa gasta cerca de 0,1\u00A0MB."
    )
}

@Composable
private fun ImportPage(viewModel: LibraryViewModel, note: Pair<Boolean, String>?, onPick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        if (note != null) EducNotice(note.second, Modifier.testTag("import_note"), danger = !note.first)
        PhoneBooksCard(viewModel, always = true)
        PhoneCoversCard(viewModel, always = true)
        SettingsGroup(title = "Antes de importar") {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Na primeira linha da planilha, escreva os nomes das colunas:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LibraryInk
                )
                Text(
                    "ISBN, ou Título e Autor\nGênero, Ano, Quantidade e Localização (opcionais)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = LibraryInk
                )
                Text(
                    "Serve planilha do Excel (.xlsx) ou CSV. Numa lista só de ISBN, o EducLib busca título e autor na internet; repetir o número conta mais um exemplar. Livro que já está no acervo não é repetido. Depois, no Wi-Fi, as capas começam a baixar sozinhas: só ISBN, título e autor vão para as bases de livros.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LibraryMuted
                )
            }
        }
        Button(
            onClick = onPick,
            colors = ButtonDefaults.buttonColors(containerColor = LibraryForest),
            shape = EducShapes.control,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Text("Escolher planilha")
        }
    }
}
