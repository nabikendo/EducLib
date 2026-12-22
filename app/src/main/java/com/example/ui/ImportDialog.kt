package com.example.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BackupPreview
import com.example.data.MergeReport
import com.example.data.PortableMediaBackup
import com.example.data.conflictLines
import com.example.data.summaryLines
import com.example.ui.theme.LibraryMuted

/** De onde vem a cópia: os dados em JSON ou o arquivo com fotos. */
sealed interface ImportSource {
    data class Json(val text: String) : ImportSource
    data class Zip(val uri: Uri) : ImportSource
}

/** [photos] é nulo quando o formato não leva fotos. */
data class ImportPreview(val copy: BackupPreview, val merge: MergeReport, val photos: Int?, val missingPhotos: Int)

/** Prévia da importação. Juntar é o padrão; substituir precisa ser escolhido. */
@Composable
fun ImportDialog(preview: ImportPreview, working: Boolean, onDismiss: () -> Unit, onConfirm: (replace: Boolean, preferIncoming: Boolean) -> Unit) {
    var replace by remember { mutableStateOf(false) }
    var preferIncoming by remember { mutableStateOf(false) }
    val copy = preview.copy
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text("Importar esta cópia?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                copy.createdAt?.let { Text("Feita em ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(it))}", color = LibraryMuted) }
                if (preview.missingPhotos > 0) Text("Cópia parcial: ${photos(preview.missingPhotos)} já não estava disponível quando ela foi feita.".fixPlural(preview.missingPhotos))
                Column(Modifier.selectableGroup()) {
                    Choice("Juntar com o que já existe", "Nada é apagado.", !replace, !working, "import_merge") { replace = false }
                    Choice("Substituir tudo", "Os dados daqui são apagados.", replace, !working, "import_replace") { replace = true }
                }
                if (replace) {
                    Text(
                        if (copy.isLegacy) "Livros e empréstimos deste aparelho serão trocados por ${copy.bookCount} livros e ${copy.loanCount} empréstimos. O resto fica como está."
                        else "A biblioteca deste aparelho será trocada por ${copy.bookCount} livros, ${copy.borrowerCount} leitores, ${copy.loanCount} empréstimos, ${copy.reservationCount} reservas e ${copy.shelfCount} estantes. Prazos e senhas ficam como estão."
                    )
                    if (preview.photos == null) Text("Esta cópia não tem fotos: as fotos de livros e leitores serão perdidas.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { preview.merge.summaryLines().forEach { Text(it) } }
                    val conflicts = preview.merge.conflictLines()
                    if (conflicts.isNotEmpty()) {
                        Text("Diferentes nos dois lados", fontWeight = FontWeight.SemiBold)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { conflicts.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) } }
                        Column(Modifier.selectableGroup()) {
                            Choice("Manter os daqui", null, !preferIncoming, !working, "conflict_local") { preferIncoming = false }
                            Choice("Usar os da cópia", null, preferIncoming, !working, "conflict_copy") { preferIncoming = true }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !working && (replace || !preview.merge.changesNothing),
                onClick = { onConfirm(replace, preferIncoming) },
                modifier = Modifier.testTag("import_confirm")
            ) { Text(if (working) "Importando…" else if (replace) "Substituir tudo" else "Juntar") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !working) { Text("Cancelar") } }
    )
}

/** Pergunta antes de gravar uma cópia sem todas as fotos. */
@Composable
fun MissingPhotosDialog(missing: List<PortableMediaBackup.MissingPhoto>, onDismiss: () -> Unit, onContinue: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (missing.size == 1) "Uma foto não pôde ser lida" else "${missing.size} fotos não puderam ser lidas") },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            missing.take(LISTED).forEach { Text("${it.name} (${it.kind})") }
            if (missing.size > LISTED) Text("e mais ${missing.size - LISTED}")
            Text("Você pode salvar a cópia ${if (missing.size == 1) "sem ela" else "sem elas"}. O arquivo fica marcado como parcial e leva a lista do que faltou.", Modifier.padding(top = 8.dp))
        }
    },
    confirmButton = { Button(onClick = onContinue) { Text(if (missing.size == 1) "Salvar sem ela" else "Salvar sem elas") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
)

private const val LISTED = 8

private fun photos(count: Int) = if (count == 1) "1 foto" else "$count fotos"
private fun String.fixPlural(count: Int) = if (count == 1) this else replace("estava disponível", "estavam disponíveis")

@Composable
private fun Choice(title: String, note: String?, selected: Boolean, enabled: Boolean, tag: String, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect).heightIn(min = 48.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RadioButton(selected, onClick = null, enabled = enabled)
        Column {
            Text(title)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
        }
    }
}
