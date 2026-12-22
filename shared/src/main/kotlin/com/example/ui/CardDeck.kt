package com.example.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOnAccent
import com.example.ui.theme.LibraryOutline
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.LibrarySurface
import com.example.ui.theme.StatusAvailableGreenText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Uma pergunta da apresentação: o que liga, por que serve e o que o botão faz. */
data class DeckCard(
    val id: String,
    val icon: ImageVector,
    val tint: Color,
    val title: String,
    val text: String,
    val accept: String,
    val done: String,
    /** O que dizer se a pessoa aceitou aqui, mas o sistema não deixou. */
    val refused: String
)

/**
 * Apresentação em cartões empilhados. "Agora não" faz o cartão cair; aceitar passa uma luz pela borda,
 * mostra que ligou e só então ele sai. Vale para o Android e para o computador.
 *
 * [onAccept] espera a resposta de verdade (a permissão do sistema, por exemplo) e devolve se ligou:
 * o cartão nunca diz "ligado" antes disso.
 */
@Composable
fun WelcomeDeck(
    cards: List<DeckCard>,
    onAccept: suspend (DeckCard) -> Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    cardShape: Shape = RoundedCornerShape(26.dp),
    buttonShape: Shape = RoundedCornerShape(14.dp)
) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var leaving by remember { mutableStateOf<Leaving?>(null) }
    var busy by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    var accepted by remember { mutableStateOf(false) }
    val exit = remember { Animatable(0f) }
    val sweep = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    suspend fun advance(wasAccepted: Boolean) {
        leaving = Leaving(cards[index], wasAccepted)
        exit.snapTo(0f)
        busy = true
        accepted = false
        refused = false
        val last = index == cards.lastIndex
        index++
        exit.animateTo(1f, tween(if (wasAccepted) 380 else 320, easing = FastOutSlowInEasing))
        leaving = null
        busy = false
        if (last) onFinished()
    }

    Box(modifier.fillMaxSize().background(LibraryPaper), contentAlignment = Alignment.Center) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(24.dp).widthIn(max = 440.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "O EducLib do seu jeito",
                style = MaterialTheme.typography.headlineMedium, color = LibraryInk, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                "Dá para mudar tudo depois, em Ajustes.",
                style = MaterialTheme.typography.bodyMedium, color = LibraryMuted, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp, bottom = 52.dp)
            )
            Box(Modifier.fillMaxWidth()) {
                // De trás para a frente: os próximos aparecem só como bordas atrás do atual.
                for (i in minOf(index + 3, cards.lastIndex) downTo index) key(cards[i].id) {
                    val depth by animateFloatAsState((i - index).toFloat(), spring(dampingRatio = 0.8f, stiffness = 260f), label = "profundidade")
                    val current = i == index
                    CardFace(
                        card = cards[i], position = "${i + 1} de ${cards.size}", shape = cardShape, buttonShape = buttonShape,
                        contentAlpha = (1f - depth).coerceIn(0f, 1f),
                        accepted = current && accepted, refused = current && refused, enabled = current && !busy,
                        sweep = if (current) sweep.value else 0f,
                        onSkip = { scope.launch { advance(false) } },
                        onAccept = {
                            busy = true
                            scope.launch {
                                if (onAccept(cards[index])) {
                                    accepted = true
                                    sweep.snapTo(0f)
                                    sweep.animateTo(1f, tween(620, easing = LinearEasing))
                                    delay(450)
                                    sweep.snapTo(0f)
                                    advance(true)
                                } else {
                                    refused = true
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier
                            .graphicsLayer {
                                // Encolher a partir do topo deixa só a borda de cima dos próximos à vista.
                                transformOrigin = TransformOrigin(0.5f, 0f)
                                translationY = -13.dp.toPx() * depth
                                val s = 1f - 0.05f * depth
                                scaleX = s; scaleY = s
                                rotationZ = depth.coerceAtMost(1f) * if (i % 2 == 0) 1.1f else -1.1f
                                alpha = (1f - 0.27f * depth).coerceIn(0f, 1f)
                            }
                            .then(if (current) Modifier else Modifier.clearAndSetSemantics {})
                    )
                }
                leaving?.let { gone ->
                    val p = exit.value
                    CardFace(
                        card = gone.card, position = "", shape = cardShape, buttonShape = buttonShape, contentAlpha = 1f,
                        accepted = gone.accepted, refused = false, enabled = false, sweep = 0f, onSkip = {}, onAccept = {},
                        modifier = Modifier
                            .graphicsLayer {
                                translationY = (if (gone.accepted) -18.dp.toPx() else 96.dp.toPx()) * p
                                rotationZ = (if (gone.accepted) -4f else 3f) * p
                                alpha = 1f - p
                            }
                            .blur((9 * p).dp)
                            .clearAndSetSemantics {}
                    )
                }
            }
            // O lugar fica reservado no último cartão, para nada pular de posição.
            TextButton(
                onClick = onFinished, enabled = !busy && index < cards.lastIndex,
                modifier = Modifier.padding(top = 20.dp).heightIn(min = 48.dp).graphicsLayer { alpha = if (index < cards.lastIndex) 1f else 0f }
                    .then(if (index < cards.lastIndex) Modifier else Modifier.clearAndSetSemantics {})
            ) { Text("Pular tudo", color = LibraryMuted) }
        }
    }
}

private class Leaving(val card: DeckCard, val accepted: Boolean)

@Composable
private fun CardFace(
    card: DeckCard,
    position: String,
    shape: Shape,
    buttonShape: Shape,
    contentAlpha: Float,
    accepted: Boolean,
    refused: Boolean,
    enabled: Boolean,
    sweep: Float,
    onSkip: () -> Unit,
    onAccept: () -> Unit,
    modifier: Modifier
) {
    val green = StatusAvailableGreenText
    Column(
        modifier
            .fillMaxWidth()
            .shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
            .clip(shape)
            .background(LibrarySurface)
            .drawWithContent {
                val outline = shape.createOutline(size, layoutDirection, this)
                if (sweep > 0f && sweep < 1f) {
                    // Um clarão atravessa o cartão da esquerda para a direita e acende a borda por onde passa.
                    val x = size.width * (sweep * 1.5f - 0.25f)
                    val reach = size.width * 0.38f
                    drawRect(Brush.radialGradient(listOf(card.tint.copy(alpha = 0.20f), Color.Transparent), Offset(x, 0f), reach * 1.3f))
                    drawContent()
                    drawOutline(outline, LibraryOutline, style = Stroke(1.dp.toPx()))
                    drawOutline(
                        outline,
                        Brush.horizontalGradient(listOf(Color.Transparent, green, Color.Transparent), x - reach, x + reach),
                        style = Stroke(4.dp.toPx())
                    )
                } else {
                    drawContent()
                    drawOutline(outline, if (accepted) green.copy(alpha = 0.6f) else LibraryOutline, style = Stroke(1.dp.toPx() * if (accepted) 2 else 1))
                }
            }
            .padding(22.dp)
            .graphicsLayer { alpha = contentAlpha }
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val chip = if (accepted) green else card.tint
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(chip.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(if (accepted) Icons.Filled.CheckCircle else card.icon, contentDescription = null, tint = chip, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(position, style = MaterialTheme.typography.labelMedium, color = LibraryMuted)
        }
        Text(card.title, style = MaterialTheme.typography.titleLarge, color = LibraryInk, modifier = Modifier.padding(top = 18.dp).semantics { heading() })
        // Os três textos ocupam o mesmo espaço: aceitar não muda a altura do cartão.
        Box(Modifier.padding(top = 6.dp).semantics { if (accepted || refused) liveRegion = LiveRegionMode.Polite }) {
            Text(
                card.text, style = MaterialTheme.typography.bodyLarge, color = LibraryMuted,
                modifier = if (accepted || refused) Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics {} else Modifier
            )
            if (accepted) Text(card.done, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = green)
            else if (refused) Text(card.refused, style = MaterialTheme.typography.bodyLarge, color = LibraryInk)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 26.dp).graphicsLayer { alpha = if (accepted) 0f else 1f }
                .then(if (accepted) Modifier.clearAndSetSemantics {} else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val colors = ButtonDefaults.buttonColors(
                containerColor = LibraryForest, contentColor = LibraryOnAccent,
                // Enquanto o sistema responde, o botão não muda de cor: um piscar cinza pareceria erro.
                disabledContainerColor = LibraryForest, disabledContentColor = LibraryOnAccent
            )
            if (refused) {
                Spacer(Modifier.weight(1f))
                Button(onClick = onSkip, enabled = enabled, shape = buttonShape, colors = colors, modifier = Modifier.heightIn(min = 48.dp)) { Text("Continuar") }
            } else {
                TextButton(onClick = onSkip, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) { Text("Agora não", color = LibraryMuted) }
                Spacer(Modifier.weight(1f))
                Button(onClick = onAccept, enabled = enabled, shape = buttonShape, colors = colors, modifier = Modifier.heightIn(min = 48.dp)) { Text(card.accept) }
            }
        }
    }
}
