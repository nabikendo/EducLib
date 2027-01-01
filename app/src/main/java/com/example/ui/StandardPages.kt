package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.print.drawModules
import com.example.print.encodeCode
import com.example.ui.theme.ChoiceGroup
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibrarySurfaceAlt
import com.google.zxing.BarcodeFormat
import java.text.Normalizer

internal const val GITHUB_URL = "https://github.com/nabikendo/EducLib"
internal const val RELEASES_URL = "https://github.com/nabikendo/EducLib/releases"
internal const val ISSUES_URL = "https://github.com/nabikendo/EducLib/issues"
internal const val PRIVACY_URL = "https://github.com/nabikendo/EducLib/blob/main/PRIVACIDADE.md"

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { Toast.makeText(context, "Não foi possível abrir o navegador.", Toast.LENGTH_LONG).show() }
}

private fun shareText(context: Context, title: String, text: String) {
    runCatching {
        context.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    putExtra(Intent.EXTRA_TEXT, text)
                }, title
            )
        )
    }.onFailure { Toast.makeText(context, "Não foi possível compartilhar.", Toast.LENGTH_LONG).show() }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = LibraryInk)
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleMedium, color = LibraryInk,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() }
    )
}

// ---------------------------------------------------------------------------------------------
// Sobre completa: versão, canal, GitHub, compartilhar QR/link, agradecimentos e licenças reais
// ---------------------------------------------------------------------------------------------

@Composable
internal fun AboutPage(onPrivacy: () -> Unit, onFeedback: () -> Unit) {
    val context = LocalContext.current
    var showQr by rememberSaveable { mutableStateOf(false) }
    val play = AppPrefs.updatesViaPlay(context)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsGroup(
            title = tr(context, "EducLib — Biblioteca Escolar", "EducLib — School Library"),
            footer = tr(
                context,
                "Gratuito, sem conta e sem nuvem: os dados ficam cifrados neste aparelho.",
                "Free, no account and no cloud: data stays encrypted on this device."
            )
        ) {
            SettingsRow(
                icon = Icons.Outlined.Info,
                title = tr(context, "Versão", "Version"),
                value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                showChevron = false
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.SystemUpdate,
                title = tr(context, "Atualizações por", "Updates via"),
                value = if (play) "Play Store" else "GitHub",
                subtitle = if (play) tr(context, "A Play Store cuida das versões novas.", "The Play Store handles new versions.")
                else tr(context, "O app procura versões novas nas releases do GitHub.", "The app checks GitHub releases for new versions."),
                showChevron = false
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Code, title = tr(context, "Código no GitHub", "Source code on GitHub"),
                subtitle = "github.com/nabikendo/EducLib", showChevron = false,
                onClick = { openUrl(context, GITHUB_URL) }
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Share, title = tr(context, "Compartilhar o EducLib", "Share EducLib"),
                subtitle = tr(context, "Manda o link de baixar para outra escola", "Send the download link to another school"),
                showChevron = false,
                onClick = {
                    shareText(
                        context, "EducLib",
                        "EducLib — biblioteca escolar gratuita, sem conta e sem nuvem. Baixar: $RELEASES_URL"
                    )
                }
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.QrCode2, title = tr(context, "QR code para baixar", "QR code to download"),
                subtitle = tr(context, "Mostre para outra pessoa apontar a câmera", "Show it for someone to point their camera"),
                showChevron = false, onClick = { showQr = true }
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Lock, title = tr(context, "Privacidade", "Privacy"),
                onClick = onPrivacy
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.BugReport, title = tr(context, "Relatar um problema", "Report a problem"),
                subtitle = tr(context, "Com diagnóstico sem dados de leitores", "With diagnostics that carry no reader data"),
                onClick = onFeedback
            )
        }

        SettingsGroup(title = tr(context, "Agradecimentos", "Acknowledgements")) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Paragraph(
                    tr(
                        context,
                        "Criado por @nabikendo, com a ajuda de quem testa nas escolas, relata erros e sugere melhorias. Obrigado a cada biblioteca que confia o acervo ao EducLib.",
                        "Created by @nabikendo, with help from everyone who tests it in schools, reports bugs and suggests improvements. Thanks to every library that trusts EducLib with its collection."
                    )
                )
                Paragraph(
                    tr(
                        context,
                        "O EducLib se apoia em projetos livres: AndroidX e Jetpack Compose, Room, Coil, OkHttp, Moshi, ZXing e SQLCipher — veja as licenças abaixo.",
                        "EducLib builds on free projects: AndroidX and Jetpack Compose, Room, Coil, OkHttp, Moshi, ZXing and SQLCipher — see the licenses below."
                    )
                )
            }
        }

        SettingsGroup(
            title = tr(context, "Licenças", "Licenses"),
            footer = tr(
                context,
                "O texto completo da GPL-3.0 está no arquivo LICENSE do código no GitHub.",
                "The full GPL-3.0 text is in the LICENSE file of the GitHub source."
            )
        ) {
            val licenses = listOf(
                "EducLib" to "GPL-3.0 ou posterior",
                "AndroidX, Jetpack Compose, Room, WorkManager, Navigation, Biometric" to "Apache 2.0",
                "Kotlin e kotlinx.coroutines" to "Apache 2.0",
                "Coil (capas)" to "Apache 2.0",
                "OkHttp e Moshi (busca de livros e cópias)" to "Apache 2.0",
                "ZXing e ZXing Android Embedded (códigos e QR)" to "Apache 2.0",
                "SQLCipher (banco cifrado)" to "BSD (Zetetic)",
                "Ícones Material" to "Apache 2.0",
                "Material Glass (efeitos do vidro)" to "Apache 2.0",
                "ARCore / Google Play Services para RA (opcional)" to "Termos do Google"
            )
            licenses.forEachIndexed { index, (name, license) ->
                if (index > 0) SettingsDivider()
                SettingsRow(
                    icon = Icons.Outlined.Description, title = name, value = license,
                    showChevron = false
                )
            }
        }
    }

    if (showQr) {
        val code = remember { encodeCode(RELEASES_URL, BarcodeFormat.QR_CODE) }
        EducDialog(
            onDismiss = { showQr = false },
            title = tr(context, "Baixar o EducLib", "Download EducLib"),
            subtitle = RELEASES_URL,
            actions = {
                TextButton(onClick = { showQr = false }) { Text(tr(context, "Fechar", "Close")) }
                Button(
                    onClick = { shareText(context, "EducLib", "Baixar o EducLib: $RELEASES_URL") },
                    colors = ButtonDefaults.buttonColors(containerColor = LibraryForest),
                    shape = EducShapes.control
                ) { Text(tr(context, "Compartilhar link", "Share link")) }
            }
        ) {
            if (code != null) Box(
                Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(20.dp))
                    .background(Color.White).padding(24.dp)
            ) {
                Canvas(
                    Modifier.size(232.dp).testTag("qr_baixar")
                        .semantics { contentDescription = "Código QR para baixar o EducLib: $RELEASES_URL" }
                ) { drawModules(code, Offset.Zero, size.width) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Privacidade (página no app; o mesmo texto está em PRIVACIDADE.md para a Play Store)
// ---------------------------------------------------------------------------------------------

@Composable
internal fun PrivacyPage() {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Paragraph("O EducLib não pede conta e não tem nuvem. Livros, leitores, empréstimos e fotos ficam cifrados neste aparelho (banco SQLCipher, chave no Android Keystore).")
        SectionTitle("O que sai do aparelho")
        Paragraph("• Buscar dados e capas de livros na internet (título, autor ou ISBN — nunca nome de aluno). Depois de importar uma planilha, a busca do título e do autor pelo ISBN começa sozinha e, no Wi-Fi, a das capas também; dá para parar.\n• Procurar o resumo de um livro no Google Livros, quando você abre a ficha de um que ainda não tem. Vão só o título e o autor. Dá para desligar em Ajustes › Biblioteca.\n• Procurar versão nova no GitHub (só na versão fora da Play Store).\n• Sincronizar com o computador e a consulta pelo celular, direto pelo Wi-Fi da escola.\n• O que você mesmo compartilhar: cópias de segurança, relatórios, diagnóstico e mensagens.\n• A carteirinha que você enviar: a imagem leva nome, foto, turma e matrícula, nunca o telefone. Se a pessoa guardar a imagem na Carteira do Google ou na Samsung Wallet, vale a política daquela empresa.")
        SectionTitle("Alunos e leitores")
        Paragraph("Nomes, turmas, telefones e fotos nunca vão para buscas na internet, diagnóstico ou relato de problema. A consulta pelo celular mostra só livros. As cópias sem senha (.json/.zip) levam esses dados: guarde-as em local privado; a cópia protegida só abre com a sua senha.")
        SectionTitle("Proteções no aparelho")
        Paragraph("Bloqueio com digital, rosto ou PIN (opcional), privacidade na tela para esconder o conteúdo dos apps recentes (opcional) e modo balcão para o monitor ver só empréstimo e devolução.")
        SectionTitle("Apagar tudo")
        Paragraph("Desinstalar o app apaga os dados deste aparelho. Antes, salve uma cópia protegida se quiser levar a biblioteca para outro aparelho.")
        OutlinedButton(
            onClick = { openUrl(context, PRIVACY_URL) },
            shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp)
        ) { Text("Abrir a página de privacidade no GitHub") }
    }
}

// ---------------------------------------------------------------------------------------------
// Permissões explicadas, com o estado de cada uma
// ---------------------------------------------------------------------------------------------

@Composable
internal fun PermissionsPage() {
    val context = LocalContext.current
    var refresh by remember { mutableStateOf(0) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    fun granted(name: String) = ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED
    val play = AppPrefs.updatesViaPlay(context)

    @Composable
    fun permissionRow(
        icon: ImageVector, title: String, why: String, state: String, actionLabel: String?, action: (() -> Unit)?
    ) {
        SettingsRow(
            icon = icon, title = title, subtitle = "$why\nEstado: $state",
            showChevron = false,
            trailing = if (action != null && actionLabel != null) {
                { TextButton(onClick = action, modifier = Modifier.heightIn(min = 48.dp)) { Text(actionLabel) } }
            } else null
        )
    }

    // refresh entra na leitura para a tela redesenhar depois do pedido.
    @Suppress("UNUSED_EXPRESSION") refresh
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsGroup(
            footer = "O EducLib só pede cada permissão na hora de usar. Negar não quebra o resto do app: só aquela função fica de fora."
        ) {
            permissionRow(
                Icons.Outlined.CameraAlt, "Câmera",
                "Ler código de barras dos livros, QR das carteirinhas e medir estantes (RA).",
                if (granted(Manifest.permission.CAMERA)) "Permitida" else "Não permitida",
                if (granted(Manifest.permission.CAMERA)) null else "Permitir"
            ) { request.launch(Manifest.permission.CAMERA) }
            SettingsDivider()
            permissionRow(
                Icons.Outlined.Notifications, "Notificações",
                "O resumo diário de devoluções, se você ligar os lembretes.",
                if (Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS)) "Permitida" else "Não permitida",
                if (Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS)) null else "Permitir"
            ) { request.launch(Manifest.permission.POST_NOTIFICATIONS) }
            SettingsDivider()
            permissionRow(
                Icons.Outlined.Wifi, "Dispositivos próximos / rede local",
                "Falar com o computador e com os celulares da consulta pelo Wi-Fi da escola (Android 17+).",
                if (Build.VERSION.SDK_INT < 37 || granted("android.permission.ACCESS_LOCAL_NETWORK")) "Permitida" else "Não permitida",
                if (Build.VERSION.SDK_INT < 37 || granted("android.permission.ACCESS_LOCAL_NETWORK")) null else "Permitir"
            ) { request.launch("android.permission.ACCESS_LOCAL_NETWORK") }
            SettingsDivider()
            permissionRow(
                Icons.Outlined.Fingerprint, "Digital, rosto ou PIN",
                "Só se você ligar o bloqueio do app. Quem confere é o Android; o EducLib não guarda senha nem digital.",
                if (com.example.security.AppLock.enabled) "Bloqueio ligado" else "Bloqueio desligado",
                null, null
            )
            SettingsDivider()
            permissionRow(
                Icons.Outlined.SystemUpdate, "Instalar atualizações",
                if (play) "Na Play Store quem instala é a loja; o EducLib nem pede esta permissão."
                else "Instalar a versão nova baixada do GitHub, depois da sua confirmação e da conferência da assinatura.",
                if (play) "Não se aplica" else "Só ao atualizar",
                null, null
            )
            SettingsDivider()
            permissionRow(
                Icons.Outlined.Wifi, "Internet",
                "Buscar dados e capas de livros e procurar versão nova. Nome de aluno nunca vai nessas buscas.",
                "Sempre", null, null
            )
        }
        OutlinedButton(
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    )
                }
            },
            shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp)
        ) { Text("Abrir permissões nos ajustes do Android") }
    }
}

// ---------------------------------------------------------------------------------------------
// Acessibilidade, aparelho (economia/FPS/sons) e idioma
// ---------------------------------------------------------------------------------------------

@Composable
internal fun AccessibilityPage() {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextSizeGroup()
        SettingsGroup(
            title = "Movimento e transparência",
            footer = "Reduzir o movimento troca as telas sem animação. O app também respeita o Android sem animações e o texto de alto contraste."
        ) {
            SwitchRow("Reduzir movimento", AppPrefs.reduceMotion) { AppPrefs.setReduceMotion(context, it) }
            SettingsDivider()
            SwitchRow(
                "Reduzir transparência",
                com.example.ui.theme.Appearance.reduceTransparency
            ) { com.example.ui.theme.Appearance.setReduceTransparency(context, it) }
        }
        SettingsGroup(title = "Leitor de tela e toque") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Paragraph("Botões e linhas têm nome para o TalkBack, os títulos são marcados como títulos e os avisos importantes são anunciados. Alvos de toque têm pelo menos 48 dp, e a situação de um empréstimo vem sempre com texto, não só com cor.")
                Paragraph("O contraste de todos os temas (claro, escuro e AMOLED) é medido em teste automático a cada mudança.")
            }
        }
    }
}

@Composable
internal fun DevicePage() {
    val context = LocalContext.current
    val maxHz = remember(context) { AppPrefs.maxRefreshRate(context) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsGroup(
            title = "Economia",
            footer = "Com a economia ligada: tela a 60 Hz, barras opacas (sem vidro) e troca de telas sem animação. A economia de bateria do Android faz o mesmo efeito sozinha."
        ) {
            SwitchRow("Modo economia", AppPrefs.economy) { AppPrefs.setEconomy(context, it) }
        }
        SettingsGroup(
            title = "Taxa de atualização da tela",
            footer = when {
                maxHz > 61f -> "Esta tela chega a ${"%.0f".format(maxHz)} Hz. Sem o limite, o EducLib usa o máximo que o aparelho oferece na mesma resolução; com o limite (ou na economia), fica em 60 Hz para gastar menos bateria."
                else -> "Esta tela é de 60 Hz, então o EducLib fica em 60 Hz. Em aparelhos de 90 ou 120 Hz ele usa a taxa maior sozinho, respeitando a economia."
            }
        ) {
            SwitchRow("Limitar a 60 Hz", AppPrefs.cap60Hz) { AppPrefs.setCap60Hz(context, it) }
        }
        SettingsGroup(title = "Sons e vibração") {
            SwitchRow("Sons de confirmação", AppPrefs.sounds) { AppPrefs.setSounds(context, it) }
            SettingsDivider()
            SwitchRow("Vibração de confirmação", AppPrefs.vibration) { AppPrefs.setVibration(context, it) }
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.VolumeUp, title = "Testar agora",
                subtitle = "Empréstimo, devolução e leitura de código confirmam assim",
                showChevron = false,
                onClick = { AppPrefs.confirmFeedback(context) }
            )
        }
    }
}

@Composable
internal fun LanguagePage() {
    val context = LocalContext.current
    val activity = context as? Activity
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ChoiceGroup(
            AppLanguage.entries.map { it.label },
            AppPrefs.language.ordinal
        ) { index ->
            val chosen = AppLanguage.entries[index]
            if (chosen != AppPrefs.language) {
                AppPrefs.setLanguage(context, chosen)
                activity?.recreate()
            }
        }
        EducNotice(
            "A tradução para o inglês cobre os menus principais e as telas novas (Sobre, permissões, diagnóstico). O restante continua em português por enquanto — nada fica escondido por causa do idioma."
        )
        Paragraph("No Automático, o app fica em português e datas e números seguem o Android. Escolhendo English, os menus principais e as telas novas passam para o inglês. Os dados da biblioteca não mudam.")
    }
}

// ---------------------------------------------------------------------------------------------
// Diagnóstico e feedback (sem dado de leitor)
// ---------------------------------------------------------------------------------------------

@Composable
internal fun DiagnosticsPage(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val borrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    val loans by viewModel.loans.collectAsStateWithLifecycle()
    val open = loans.count { it.returnDate == null }
    val overdue = loans.count { it.returnDate == null && it.calculatedIsOverdue() }
    val diagnostic = remember(books.size, borrowers.size, open, overdue) {
        Diagnostics.text(context, books.size, borrowers.size, open, overdue)
    }
    var message by rememberSaveable { mutableStateOf("") }
    var attach by rememberSaveable { mutableStateOf(true) }

    val saveDiagnostic = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(diagnostic.toByteArray()) } != null
            }.getOrDefault(false)
            Toast.makeText(context, if (ok) "Diagnóstico salvo." else "Não foi possível salvar.", Toast.LENGTH_LONG).show()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsGroup(
            title = "Diagnóstico",
            footer = "Só versão, aparelho, tema e contagens. Nenhum nome, turma, telefone, foto ou título — confira o texto abaixo antes de enviar."
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    diagnostic, style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace, color = LibraryInk,
                    modifier = Modifier.testTag("diagnostico_texto")
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { shareText(context, "Diagnóstico do EducLib", diagnostic) },
                colors = ButtonDefaults.buttonColors(containerColor = LibraryForest),
                shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Compartilhar diagnóstico") }
            OutlinedButton(
                onClick = { saveDiagnostic.launch("educlib-diagnostico.txt") },
                shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Salvar em arquivo") }
        }
        SettingsGroup(
            title = "Relatar um problema ou ideia",
            footer = "Não escreva nome de aluno aqui. O relato abre no app que você escolher (e-mail, WhatsApp…) ou na página de problemas do GitHub."
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EducField(
                    label = "O que aconteceu?", value = message, onValueChange = { message = it },
                    placeholder = "Conte o passo a passo, sem dados de alunos",
                    singleLine = false, minLines = 3
                )
                SwitchRow("Juntar o diagnóstico acima", attach) { attach = it }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    val text = buildString {
                        appendLine(message.ifBlank { "(sem descrição)" })
                        if (attach) { appendLine(); append(diagnostic) }
                    }
                    shareText(context, "Relato — EducLib ${BuildConfig.VERSION_NAME}", text)
                },
                colors = ButtonDefaults.buttonColors(containerColor = LibraryForest),
                shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Enviar relato") }
            OutlinedButton(
                onClick = { openUrl(context, ISSUES_URL) },
                shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Abrir no GitHub") }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Boas-vindas (3 telas, só na primeira vez)
// ---------------------------------------------------------------------------------------------

@Composable
internal fun OnboardingDialog(onDone: () -> Unit) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableStateOf(0) }
    val pages = listOf(
        Triple(
            Icons.AutoMirrored.Outlined.MenuBook,
            tr(context, "Bem-vindo ao EducLib", "Welcome to EducLib"),
            tr(
                context,
                "Cadastre os livros do acervo lendo o código de barras ou buscando pelo título. Depois traga os leitores por planilha, em Leitores.",
                "Add books by scanning the barcode or searching by title. Then import readers from a spreadsheet, under Readers."
            )
        ),
        Triple(
            Icons.Outlined.People,
            tr(context, "Empréstimos sem papel", "Loans without paper"),
            tr(
                context,
                "Empreste, renove e receba vários livros de uma vez. O app avisa quem está com atraso e monta a fila de reservas. Um monitor pode atender no modo balcão, vendo só empréstimo e devolução.",
                "Lend, renew and return several books at once. The app flags overdue loans and manages the reservation queue. A monitor can help in desk mode, seeing only loans and returns."
            )
        ),
        Triple(
            Icons.Outlined.Lock,
            tr(context, "Tudo fica neste aparelho", "Everything stays on this device"),
            tr(
                context,
                "Sem conta e sem nuvem: os dados dos alunos ficam cifrados aqui. Salve uma cópia protegida em Ajustes → Segurança e dados → Cópia de segurança para não perder a biblioteca se o aparelho quebrar.",
                "No account and no cloud: student data stays encrypted here. Save a protected backup in Settings → Backup so the library survives a broken device."
            )
        )
    )
    val (icon, title, body) = pages[step]
    EducDialog(
        onDismiss = onDone,
        title = title,
        subtitle = "${step + 1} de ${pages.size}",
        actions = {
            if (step > 0) TextButton(onClick = { step-- }) { Text(tr(context, "Voltar", "Back")) }
            TextButton(onClick = onDone) { Text(tr(context, "Pular", "Skip")) }
            Button(
                onClick = { if (step == pages.lastIndex) onDone() else step++ },
                colors = ButtonDefaults.buttonColors(containerColor = LibraryForest),
                shape = EducShapes.control, modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(if (step == pages.lastIndex) tr(context, "Começar", "Start") else tr(context, "Continuar", "Continue")) }
        }
    ) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(LibrarySurfaceAlt),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = null, tint = LibraryForest, modifier = Modifier.size(34.dp)) }
        Paragraph(body)
    }
}

// ---------------------------------------------------------------------------------------------
// Busca global: livros, leitores e ajustes num lugar só
// ---------------------------------------------------------------------------------------------

/** Aberta pelo atalho do ícone, por Ajustes ou pelo botão no Acervo. */
internal object GlobalSearch {
    var open by mutableStateOf(false)
}

private fun normalized(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

internal fun globalSearchMatches(query: String, vararg fields: String): Boolean {
    val q = normalized(query.trim())
    if (q.length < 2) return false
    return fields.any { normalized(it).contains(q) }
}

@Composable
internal fun GlobalSearchDialog(
    viewModel: LibraryViewModel,
    onBook: (BookEntity) -> Unit,
    onBorrower: (BorrowerEntity) -> Unit,
    onSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val books by viewModel.allBooks.collectAsStateWithLifecycle()
    val borrowers by viewModel.allBorrowers.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val foundBooks = remember(query, books) {
        books.filter { globalSearchMatches(query, it.title, it.author, it.isbn, it.location, it.genre) }.take(20)
    }
    val foundBorrowers = remember(query, borrowers) {
        borrowers.filter { globalSearchMatches(query, it.name, it.classRoom, it.identifier, it.type) }.take(20)
    }
    val menuMoves = menuHasTwoPlaces()
    val settingsEntries = settingsPlaces.filter { (menuMoves || !it.tabletOnly) && globalSearchMatches(query, it.label, it.topic.title) }

    EducDialog(
        onDismiss = onDismiss,
        title = "Busca global",
        subtitle = "Livros, leitores e ajustes",
        maxWidth = 560.dp,
        actions = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    ) {
        EducField(
            label = "Procurar", value = query, onValueChange = { query = it },
            placeholder = "Título, autor, leitor, turma ou ajuste",
            modifier = Modifier.testTag("busca_global_campo")
        )
        if (query.trim().length < 2) {
            Paragraph("Digite pelo menos duas letras. A busca é neste aparelho e não sai daqui.")
        } else if (foundBooks.isEmpty() && foundBorrowers.isEmpty() && settingsEntries.isEmpty()) {
            Paragraph("Nada encontrado para “${query.trim()}”. Confira a escrita ou tente parte do nome.")
        }
        if (foundBooks.isNotEmpty()) {
            SectionTitle("Livros")
            foundBooks.forEach { book ->
                Row(
                    Modifier.fillMaxWidth().clickable { onBook(book) }
                        .heightIn(min = 52.dp).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, tint = LibraryForest)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(book.title, style = MaterialTheme.typography.bodyLarge, color = LibraryInk)
                        Text(
                            listOf(book.author, book.location).filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall, color = LibraryMuted
                        )
                    }
                    Text(
                        if (book.availableQuantity > 0) "Disponível" else "Emprestado",
                        style = MaterialTheme.typography.labelMedium, color = LibraryMuted
                    )
                }
            }
        }
        if (foundBorrowers.isNotEmpty()) {
            SectionTitle("Leitores")
            foundBorrowers.forEach { borrower ->
                Row(
                    Modifier.fillMaxWidth().clickable { onBorrower(borrower) }
                        .heightIn(min = 52.dp).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.People, contentDescription = null, tint = LibraryForest)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(borrower.name, style = MaterialTheme.typography.bodyLarge, color = LibraryInk)
                        Text(
                            listOf(borrower.type, borrower.classRoom.ifBlank { borrower.identifier })
                                .filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall, color = LibraryMuted
                        )
                    }
                }
            }
        }
        if (settingsEntries.isNotEmpty()) {
            SectionTitle("Ajustes")
            settingsEntries.forEach { entry ->
                Row(
                    Modifier.fillMaxWidth().clickable { SettingsLink.place = entry; onSettings() }
                        .heightIn(min = 48.dp).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(entry.topic.icon, contentDescription = null, tint = LibraryForest)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.label, style = MaterialTheme.typography.bodyLarge, color = LibraryInk)
                        if (entry.label != entry.topic.title) Text(entry.topic.title, style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
                    }
                }
            }
        }
    }
}
