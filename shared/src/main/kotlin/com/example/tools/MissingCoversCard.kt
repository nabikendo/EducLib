package com.example.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.network.BulkEnd
import com.example.network.BulkRun
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOnAccent
import com.example.ui.theme.LibraryOutline
import com.example.ui.theme.LibrarySurface

/** Poucos livros sem capa não pedem um aviso; e quem fechou o aviso só o vê de novo se faltarem mais algumas. */
fun offersCovers(missing: Int, run: BulkRun?, dismissedAt: Int): Boolean = run != null || missing >= dismissedAt + 5

internal fun bulkProgress(run: BulkRun): String =
    "${run.done} de ${run.total} livros. " + if (run.resting) "As bases de livros pediram uma pausa; a busca continua sozinha em instantes." else "Pode continuar usando o app, sem fechá-lo."

internal fun coversTitle(missing: Int, run: BulkRun?): String = when {
    run == null -> if (missing == 1) "Falta a capa de 1 livro" else "Faltam as capas de $missing livros"
    run.end == null -> "Baixando as capas"
    run.saved == 0 -> "Nenhuma capa baixada"
    run.saved == 1 -> "1 capa baixada"
    else -> "${run.saved} capas baixadas"
}

internal fun coversDetail(missing: Int, run: BulkRun?): String {
    val left = if (missing == 1) "1 livro ainda está sem capa." else "$missing livros ainda estão sem capa."
    return when (run?.end) {
        null -> if (run == null) "O EducLib procura todas de uma vez na internet, pelo ISBN ou pelo título."
            else bulkProgress(run)
        BulkEnd.DONE -> if (missing == 0) "Todos os livros têm capa." else "$left Neles, abra o livro e escolha uma foto."
        BulkEnd.STOPPED -> left
        BulkEnd.NO_ANSWER -> "As bases de livros não responderam. Confira a internet e continue. $left"
        BulkEnd.NOT_SAVED -> "Não deu para guardar as capas. Confira o espaço livre. $left"
    }
}

/** As cores do aviso; a vitrine do tablet é sempre escura e passa as dela. */
class CoversColors(
    val container: Color = LibrarySurface, val outline: Color = LibraryOutline, val ink: Color = LibraryInk, val muted: Color = LibraryMuted,
    val accent: Color = LibraryForest, val onAccent: Color = LibraryOnAccent
)

/** O aviso de uma busca em lote: o que falta, o andamento com "Parar" e como terminou. [buttons] são os de quando ela não está correndo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BulkCard(
    title: String, detail: String, run: BulkRun?, tag: String, onStop: () -> Unit, modifier: Modifier = Modifier, note: String? = null, colors: CoversColors = CoversColors(),
    buttons: @Composable () -> Unit
) {
    Surface(modifier.fillMaxWidth().testTag("${tag}_card"), RoundedCornerShape(20.dp), colors.container, border = BorderStroke(0.5.dp, colors.outline)) {
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 8.dp)) {
            Column(Modifier.semantics { if (run?.end != null) liveRegion = LiveRegionMode.Polite }) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colors.ink)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 2.dp))
                if (note != null && run == null) Text(note, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.padding(top = 2.dp))
            }
            val running = run != null && run.end == null
            if (running) LinearProgressIndicator(
                progress = { if (run.total == 0) 0f else run.done.toFloat() / run.total }, color = colors.accent, trackColor = colors.accent.copy(alpha = 0.18f), modifier = Modifier.fillMaxWidth().padding(top = 12.dp, end = 4.dp)
            )
            FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), itemVerticalAlignment = Alignment.CenterVertically) {
                if (running) BulkTextButton("Parar", "${tag}_stop", colors, onStop) else buttons()
            }
        }
    }
}

@Composable
fun BulkTextButton(text: String, tag: String, colors: CoversColors, onClick: () -> Unit) = TextButton(onClick, Modifier.heightIn(min = 48.dp).testTag(tag)) { Text(text, color = colors.accent) }

@Composable
fun BulkMainButton(text: String, tag: String, colors: CoversColors, onClick: () -> Unit) =
    Button(onClick, Modifier.heightIn(min = 48.dp).testTag(tag), colors = ButtonDefaults.buttonColors(colors.accent, colors.onAccent)) { Text(text) }

/** As capas que faltam no acervo: oferece baixar, mostra o andamento e conta como terminou. */
@Composable
fun MissingCoversCard(missing: Int, run: BulkRun?, onStart: () -> Unit, onStop: () -> Unit, onDismiss: (() -> Unit)?, modifier: Modifier = Modifier, note: String? = null, colors: CoversColors = CoversColors()) {
    BulkCard(coversTitle(missing, run), coversDetail(missing, run), run, "covers", onStop, modifier, note, colors) {
        if (onDismiss != null) BulkTextButton(if (run == null) "Agora não" else "Fechar", "covers_close", colors, onDismiss)
        if (run?.end != BulkEnd.DONE && missing > 0) BulkMainButton(if (run == null) "Baixar capas" else "Continuar", "covers_start", colors, onStart)
    }
}
