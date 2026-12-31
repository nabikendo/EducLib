package com.example.print

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.StatusAvailableGreenText
import kotlinx.coroutines.launch

/** A carteirinha na tela: chega inclinada, os pontos se juntam no QR e ela avisa que está pronta. Um toque pula a animação. */
@Composable
fun AnimatedTicket(info: TicketInfo, width: Dp, modifier: Modifier = Modifier, format: CardFormat = CardFormat.TICKET) {
    val measurer = rememberTextMeasurer(64)
    val progress = remember(info) { Animatable(0f) }
    val tilt = remember(info) { Animatable(1f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(info) {
        launch { tilt.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 120f)) }
        progress.animateTo(1f, tween(1700, easing = LinearEasing))
    }
    val ready = progress.value >= 1f
    val spoken = "Carteirinha de ${info.name}. " + info.fields.joinToString(". ") { "${it.first.lowercase()} ${it.second}" }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(
            Modifier
                .width(width)
                .aspectRatio(1f / format.ratio)
                .graphicsLayer {
                    rotationZ = 5f * tilt.value
                    scaleX = 1f - 0.08f * tilt.value; scaleY = scaleX
                }
                .shadow(8.dp, remember(format) { CardShape(format) }, clip = false)
                .clickable(remember { MutableInteractionSource() }, indication = null, enabled = !ready) { scope.launch { progress.snapTo(1f) } }
                .semantics { contentDescription = spoken }
        ) { drawTicket(info, measurer, progress.value, format) }
        Row(Modifier.padding(top = 18.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
            if (ready) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusAvailableGreenText, modifier = Modifier.size(18.dp))
                Text("Pronta para ler", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = StatusAvailableGreenText, modifier = Modifier.padding(start = 6.dp))
            } else Text("Gerando o código…", style = MaterialTheme.typography.labelLarge, color = LibraryMuted)
        }
    }
}

/** A etiqueta do livro como ela sai impressa. */
@Composable
fun BookLabel(info: LabelInfo, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.aspectRatio(LABEL_RATIO).semantics { contentDescription = "Etiqueta de ${info.title}: ${info.cdd}, ${info.notation}, código ${info.code.text}" }) {
        drawLabel(info, measurer)
    }
}
