package com.example.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.news.NoteBlock
import com.example.news.NotesPlatform
import com.example.news.NotesRelease
import com.example.news.ReleaseNotes
import com.example.news.VersionNotes
import com.example.news.noteSpans
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted

/**
 * Novidades da versão do computador. O texto vem de `novidades/NOVIDADES.md`, que entra no programa
 * como recurso (ver `resources` em desktop/build.gradle.kts), o mesmo arquivo do Android e da release.
 */
object DesktopNews {
    const val RESOURCE = "/NOVIDADES.md"

    fun releases(): List<NotesRelease> = runCatching {
        DesktopNews::class.java.getResourceAsStream(RESOURCE)?.bufferedReader(Charsets.UTF_8)?.use { ReleaseNotes.parse(it.readText()) }
    }.getOrNull().orEmpty()

    /**
     * O que mostrar ao abrir. Quem acabou de instalar passa pela apresentação, que já marca a versão
     * como vista; por isso aqui a ausência de registro quer dizer que a pessoa veio de uma versão antiga.
     */
    fun pending(prefs: DesktopPreferences, current: String = AppVersion.NAME): List<VersionNotes> {
        val notes = ReleaseNotes.toShow(releases(), NotesPlatform.DESKTOP, prefs.lastSeenNews, current, freshInstall = false)
        if (notes.isEmpty() && prefs.lastSeenNews != current) runCatching { prefs.lastSeenNews = current }
        return notes
    }

    fun installed(current: String = AppVersion.NAME): VersionNotes? =
        ReleaseNotes.forVersion(releases(), NotesPlatform.DESKTOP, current)
}

@Composable
internal fun NewsDialog(notes: List<VersionNotes>, onDismiss: () -> Unit) {
    val single = notes.size == 1
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Novidades do EducLib")
                Text(
                    if (single) "Versão ${notes.first().version}" else "Versões " + notes.dropLast(1).joinToString(", ") { it.version } + " e " + notes.last().version,
                    fontSize = 14.sp,
                    color = LibraryMuted
                )
            }
        },
        text = {
            Column(
                Modifier.widthIn(min = 420.dp, max = 560.dp).heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                notes.forEachIndexed { index, version ->
                    if (!single) Text("Versão ${version.version}", fontWeight = FontWeight.Bold, color = LibraryForest)
                    NoteBlocks(version.blocks)
                    if (!single && index < notes.lastIndex) HorizontalDivider(color = LibraryMuted.copy(alpha = 0.25f))
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = LibraryForest)) { Text("Continuar") }
        }
    )
}

@Composable
private fun NoteBlocks(blocks: List<NoteBlock>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is NoteBlock.Heading -> Text(
                    styled(block.text),
                    fontWeight = FontWeight.Bold,
                    color = LibraryInk,
                    modifier = Modifier.padding(top = if (index == 0) 0.dp else 6.dp)
                )
                is NoteBlock.Item -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", color = LibraryForest)
                    Text(styled(block.text), color = LibraryInk)
                }
                is NoteBlock.Paragraph -> Text(styled(block.text), color = LibraryInk)
            }
        }
    }
}

private fun styled(text: String): AnnotatedString = buildAnnotatedString {
    noteSpans(text).forEach { span ->
        if (span.bold) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(span.text) } else append(span.text)
    }
}
