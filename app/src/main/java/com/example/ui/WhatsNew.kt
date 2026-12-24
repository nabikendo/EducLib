package com.example.ui

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.news.NoteBlock
import com.example.news.NotesPlatform
import com.example.news.NotesRelease
import com.example.news.ReleaseNotes
import com.example.news.VersionNotes
import com.example.news.noteSpans
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val NEWS_PREFERENCES = "whats_new_preferences"
private const val KEY_LAST_SEEN = "last_seen_version"

/** Nome do arquivo `novidades/NOVIDADES.md` dentro do APK (ver `assets` em app/build.gradle.kts). */
internal const val NEWS_ASSET = "NOVIDADES.md"

/**
 * Novidades da versão instalada. Aparecem uma vez, na primeira abertura depois de uma atualização,
 * e de novo quando a pessoa pede em Ajustes. O texto vem do APK, então funciona sem internet.
 */
internal object WhatsNew {
    fun releases(context: Context): List<NotesRelease> = runCatching {
        context.assets.open(NEWS_ASSET).bufferedReader(Charsets.UTF_8).use { ReleaseNotes.parse(it.readText()) }
    }.getOrElse { exception ->
        Log.w("WhatsNew", "Could not read the release notes asset.", exception)
        emptyList()
    }

    /** Instalação nova: o Android grava a mesma hora para a instalação e para a última atualização. */
    @Suppress("DEPRECATION")
    fun isFreshInstall(context: Context): Boolean = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime == info.lastUpdateTime
    }.getOrDefault(false)

    fun lastSeen(context: Context): String? =
        context.getSharedPreferences(NEWS_PREFERENCES, Context.MODE_PRIVATE).getString(KEY_LAST_SEEN, null)

    fun markSeen(context: Context, version: String) {
        context.getSharedPreferences(NEWS_PREFERENCES, Context.MODE_PRIVATE).edit().putString(KEY_LAST_SEEN, version).apply()
    }

    /** O que mostrar agora. Se não há nada, já guarda a versão como vista. */
    fun pending(context: Context, current: String = BuildConfig.VERSION_NAME): List<VersionNotes> {
        val notes = ReleaseNotes.toShow(
            releases = releases(context),
            platform = NotesPlatform.ANDROID,
            lastSeen = lastSeen(context),
            current = current,
            freshInstall = isFreshInstall(context),
        )
        if (notes.isEmpty() && lastSeen(context) != current) markSeen(context, current)
        return notes
    }

    /** As novidades da versão instalada, para o item de Ajustes. */
    fun installed(context: Context): VersionNotes? =
        ReleaseNotes.forVersion(releases(context), NotesPlatform.ANDROID, BuildConfig.VERSION_NAME)
}

/**
 * Na primeira abertura depois de atualizar, mostra o que mudou. [onDone] é chamado quando não há
 * nada a mostrar ou quando a pessoa fecha a tela; só então o aviso de atualização pode aparecer.
 */
@Composable
fun WhatsNewPrompt(onDone: () -> Unit) {
    val context = LocalContext.current
    var notes by remember { mutableStateOf<List<VersionNotes>>(emptyList()) }

    LaunchedEffect(Unit) {
        val found = withContext(Dispatchers.IO) { WhatsNew.pending(context) }
        if (found.isEmpty()) onDone() else notes = found
    }

    if (notes.isEmpty()) return
    WhatsNewDialog(notes) {
        WhatsNew.markSeen(context, BuildConfig.VERSION_NAME)
        notes = emptyList()
        onDone()
    }
}

/** "17.2.0", "17.2.0 e 17.1.1" ou "17.2.0, 17.1.1 e 17.1.0". */
internal fun versionList(versions: List<String>): String = when (versions.size) {
    0 -> ""
    1 -> versions.first()
    else -> versions.dropLast(1).joinToString(", ") + " e " + versions.last()
}

@Composable
fun WhatsNewDialog(notes: List<VersionNotes>, onDismiss: () -> Unit) {
    val single = notes.size == 1
    EducDialog(
        onDismiss = onDismiss,
        title = "Novidades do EducLib",
        subtitle = if (single) "Versão ${notes.first().version}" else "Versões ${versionList(notes.map { it.version })}",
        maxWidth = 520.dp,
        actions = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = LibraryForest),
                shape = EducShapes.control,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Continuar") }
        }
    ) {
        notes.forEachIndexed { index, version ->
            if (!single) {
                Text(
                    "Versão ${version.version}",
                    style = MaterialTheme.typography.labelLarge,
                    color = LibraryForest,
                    modifier = Modifier.semantics { heading() }
                )
            }
            NoteBlocks(version.blocks)
            if (!single && index < notes.lastIndex) HorizontalDivider(color = LibraryMuted.copy(alpha = 0.25f))
        }
    }
}

@Composable
private fun NoteBlocks(blocks: List<NoteBlock>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is NoteBlock.Heading -> Text(
                    styled(block.text),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = LibraryInk,
                    modifier = Modifier
                        .padding(top = if (index == 0) 0.dp else 6.dp)
                        .semantics { heading() }
                )
                is NoteBlock.Item -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", style = MaterialTheme.typography.bodyMedium, color = LibraryForest)
                    Text(styled(block.text), style = MaterialTheme.typography.bodyMedium, color = LibraryInk)
                }
                is NoteBlock.Paragraph -> Text(styled(block.text), style = MaterialTheme.typography.bodyMedium, color = LibraryInk)
            }
        }
    }
}

private fun styled(text: String): AnnotatedString = buildAnnotatedString {
    noteSpans(text).forEach { span ->
        if (span.bold) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(span.text) } else append(span.text)
    }
}
