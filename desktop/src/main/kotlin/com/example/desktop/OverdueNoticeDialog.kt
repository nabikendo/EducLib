package com.example.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notice.NoticeRecipient
import com.example.notice.NoticeTarget
import com.example.notice.OverdueGroup
import com.example.notice.overdueNoticeText
import com.example.notice.phoneProblem
import com.example.notice.savesPhoneToCadastro
import com.example.notice.whatsAppLink
import com.example.notice.whatsAppNumber
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.StatusOverdueRedText
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI

/** Aviso de atraso no computador: o texto vem pronto com todos os livros atrasados do leitor. */
@Composable
internal fun OverdueNoticeDialog(
    group: OverdueGroup,
    onSavePhone: (String) -> Unit,
    onMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    val now = remember { System.currentTimeMillis() }
    WhatsAppNoticeDialog(group, "Avisar ${group.name} sobre o atraso", { overdueNoticeText(group, it, now) }, onSavePhone, onMessage, onClose)
}

/**
 * Um aviso pronto, de atraso ou de reserva, para o leitor ou para o responsável.
 * "Copiar" põe o texto na área de transferência e "Abrir no WhatsApp" abre o WhatsApp (app ou Web)
 * com a mensagem escrita. Nada é enviado sem a pessoa apertar enviar lá. [onOpened] roda quando a conversa abriu.
 */
@Composable
internal fun WhatsAppNoticeDialog(
    target: NoticeTarget,
    title: String,
    text: (NoticeRecipient) -> String,
    onSavePhone: (String) -> Unit,
    onMessage: (String) -> Unit,
    onClose: () -> Unit,
    onOpened: () -> Unit = onClose
) {
    var recipient by remember { mutableStateOf(NoticeRecipient.READER) }
    var phone by remember { mutableStateOf(target.phone) }
    var message by remember(recipient) { mutableStateOf(text(recipient)) }
    val problem = phoneProblem(phone)

    fun savePhoneIfChanged() {
        val typed = phone.trim()
        if (savesPhoneToCadastro(target, recipient) && typed.isNotEmpty() && problem == null && typed != target.phone.trim()) onSavePhone(typed)
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(
                Modifier.widthIn(min = 420.dp, max = 560.dp).heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (target.isStudent) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(recipient == NoticeRecipient.READER, { recipient = NoticeRecipient.READER }, label = { Text("Para o aluno") })
                        FilterChip(recipient == NoticeRecipient.GUARDIAN, { recipient = NoticeRecipient.GUARDIAN }, label = { Text("Para o responsável") })
                    }
                }
                OutlinedTextField(
                    phone, { phone = it },
                    label = { Text(if (recipient == NoticeRecipient.GUARDIAN && target.isStudent) "Telefone do responsável" else "Telefone") },
                    placeholder = { Text("(63) 98888-7777") },
                    singleLine = true,
                    isError = problem != null,
                    supportingText = {
                        Text(
                            problem ?: when {
                                phone.isBlank() -> "Sem número, o WhatsApp abre para você escolher o contato."
                                savesPhoneToCadastro(target, recipient) -> "Se mudar o número aqui, o cadastro do leitor é atualizado."
                                target.isStudent && recipient == NoticeRecipient.GUARDIAN -> "Este número não muda o cadastro do aluno."
                                else -> ""
                            }
                        )
                    }
                )
                OutlinedTextField(message, { message = it }, label = { Text("Mensagem") }, minLines = 6)
                Text(
                    "O EducLib não envia nada sozinho. Você confere a mensagem e envia no WhatsApp.",
                    fontSize = 12.sp,
                    color = LibraryMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    savePhoneIfChanged()
                    val opened = runCatching { Desktop.getDesktop().browse(URI(whatsAppLink(whatsAppNumber(phone), message))) }.isSuccess
                    if (opened) onOpened() else onMessage("Não foi possível abrir o WhatsApp. Use Copiar e cole a mensagem.")
                },
                enabled = problem == null && message.isNotBlank()
            ) { Text("Abrir no WhatsApp") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    val copied = runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(message), null) }.isSuccess
                    onMessage(if (copied) "Mensagem copiada." else "Não foi possível copiar a mensagem.")
                }) { Text("Copiar") }
                TextButton(onClick = onClose) { Text("Fechar") }
            }
        }
    )
}

/** Lista de leitores com atraso, do maior atraso para o menor, cada um com o seu aviso. */
@Composable
internal fun OverdueNoticesDialog(groups: List<OverdueGroup>, onPick: (OverdueGroup) -> Unit, onClose: () -> Unit) {
    val now = remember { System.currentTimeMillis() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Avisar atrasados") },
        text = {
            Column(
                Modifier.widthIn(min = 420.dp, max = 560.dp).heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("A mensagem de cada leitor já vem escrita. Nada é enviado sem você apertar enviar.", fontSize = 12.sp, color = LibraryMuted)
                if (groups.isEmpty()) Text("Ninguém está com atraso agora.")
                groups.forEach { g ->
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(g.name)
                            val late = g.daysLate(now)
                            Text(
                                listOfNotNull(
                                    g.loanClass,
                                    if (g.books == 1) "1 livro" else "${g.books} livros",
                                    if (late == 1) "1 dia de atraso" else "$late dias de atraso",
                                    if (g.phone.isBlank()) "sem telefone" else null
                                ).joinToString(" · "),
                                fontSize = 12.sp,
                                color = if (late >= 7) StatusOverdueRedText else LibraryMuted
                            )
                        }
                        TextButton(onClick = { onPick(g) }) { Text("Avisar") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Fechar") } }
    )
}
