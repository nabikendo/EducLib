package com.example.desk

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryControlOutline
import com.example.ui.theme.LibrarySage
import com.example.ui.theme.LibrarySageStrong
import com.example.ui.theme.LibrarySurface
import com.example.ui.theme.LibrarySurfaceAlt
import com.example.ui.theme.StatusBorrowedAmberText
import kotlin.math.abs

/** Tons das iniciais: sempre o mesmo para o mesmo nome, com texto branco legível. */
private val Initials = listOf(Color(0xFF26606B), Color(0xFF7A2E3A), Color(0xFF4A4A78), Color(0xFF8A4B2F), Color(0xFF2F5D50), Color(0xFF65455E))

/**
 * Campo que junta escolhas em etiquetas. Digitar filtra a lista; tocar ou apertar Enter marca e desmarca;
 * as setas andam na lista, Backspace com o campo vazio tira a última etiqueta e Esc fecha a lista.
 *
 * [onCode] recebe o texto no Enter, antes de a lista escolher: devolve true se era um código (carteirinha
 * ou livro lido por um leitor USB) e já cuidou dele. Quem andou com as setas escolhe na lista mesmo assim.
 * [startFocused] deixa o campo pronto para o leitor USB assim que a janela abre.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TokenField(
    label: String,
    placeholder: String,
    options: List<TokenOption>,
    selected: List<TokenOption>,
    onChange: (List<TokenOption>) -> Unit,
    modifier: Modifier = Modifier,
    single: Boolean = false,
    startOpen: Boolean = false,
    emptyText: String = "Nada encontrado.",
    tag: String = label,
    onQueryChange: (String) -> Unit = {},
    onCode: ((String) -> Boolean)? = null,
    startFocused: Boolean = false,
    action: (@Composable () -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(startOpen) }
    var focused by remember { mutableStateOf(false) }
    var active by remember { mutableIntStateOf(0) }
    var moved by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val list = rememberLazyListState()
    val shown = remember(query, options) { filterOptions(query, options) }

    LaunchedEffect(shown) { active = active.coerceIn(0, shown.lastIndex.coerceAtLeast(0)) }
    LaunchedEffect(active, open) {
        if (!open || shown.isEmpty()) return@LaunchedEffect
        val visible = list.layoutInfo.visibleItemsInfo
        val whole = visible.any { it.index == active && it.offset >= 0 && it.offset + it.size <= list.layoutInfo.viewportEndOffset }
        if (!whole) list.animateScrollToItem((active - 1).coerceAtLeast(0))
    }

    LaunchedEffect(Unit) { if (startFocused) focus.requestFocus() }

    fun type(value: String) { query = value; onQueryChange(value); active = 0; moved = false; open = true }
    fun toggle(option: TokenOption) {
        val already = selected.any { it.id == option.id }
        if (!already && !option.enabled) return
        onChange(if (already) selected.filter { it.id != option.id } else if (single) listOf(option) else selected + option)
        if (query.isNotEmpty()) { query = ""; onQueryChange("") }
        if (single && !already) open = false
        shown.indexOf(option).takeIf { it >= 0 && query.isEmpty() }?.let { active = options.indexOf(option).coerceAtLeast(0) }
    }

    fun enter() {
        if (query.isNotBlank() && !moved && onCode?.invoke(query.trim()) == true) {
            query = ""; onQueryChange(""); active = 0
            if (single) open = false
        } else shown.getOrNull(active)?.let(::toggle)
    }

    Column(modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = LibraryMuted, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(LibrarySurface)
                .border(if (focused) 2.dp else 1.dp, if (focused) LibraryForest else LibraryControlOutline.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                .clickable(onClickLabel = "Escrever em $label") { focus.requestFocus(); open = true }
                .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 500f))
                .padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowRow(
                Modifier.weight(1f).padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                selected.forEach { token -> key(token.id) { Chip(token) { onChange(selected.filter { it.id != token.id }) } } }
                BasicTextField(
                    value = query, onValueChange = ::type, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = LibraryInk), cursorBrush = SolidColor(LibraryForest),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onDone = { if (query.isNotBlank()) enter() else open = false }),
                    modifier = Modifier
                        .weight(1f)
                        // A largura pedida decide a quebra; o peso depois estica até o fim da linha.
                        .width(if (selected.isEmpty()) 160.dp else if (single) 16.dp else 80.dp)
                        .heightIn(min = 36.dp)
                        .focusRequester(focus)
                        .onFocusChanged { focused = it.isFocused; if (it.isFocused) open = true }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.key) {
                                Key.DirectionDown -> { moved = true; if (open) active = (active + 1).coerceAtMost(shown.lastIndex.coerceAtLeast(0)) else open = true; true }
                                Key.DirectionUp -> { moved = true; active = (active - 1).coerceAtLeast(0); true }
                                Key.Enter, Key.NumPadEnter -> if (open) { enter(); true } else false
                                Key.Backspace -> if (query.isEmpty() && selected.isNotEmpty()) { onChange(selected.dropLast(1)); true } else false
                                Key.Escape -> if (open) { open = false; true } else false
                                else -> false
                            }
                        }
                        .testTag("campo_$tag")
                        .semantics { contentDescription = label },
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty() && selected.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            field()
                        }
                    }
                )
            }
            action?.invoke()
            IconButton(onClick = { open = !open; if (open) focus.requestFocus() }, modifier = Modifier.size(48.dp)) {
                Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = if (open) "Fechar a lista" else "Abrir a lista", tint = LibraryMuted)
            }
        }
        AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LibrarySurface).border(1.dp, LibraryControlOutline.copy(alpha = 0.35f), RoundedCornerShape(14.dp))) {
                if (shown.isEmpty()) Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = LibraryMuted, modifier = Modifier.padding(16.dp))
                else LazyColumn(
                    state = list,
                    modifier = Modifier
                        .heightIn(max = 236.dp)
                        // As pontas da lista somem aos poucos quando há mais para ver.
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val fade = 26.dp.toPx() / size.height
                            val top = if (list.canScrollBackward) Color.Transparent else Color.Black
                            val bottom = if (list.canScrollForward) Color.Transparent else Color.Black
                            drawRect(Brush.verticalGradient(0f to top, fade to Color.Black, 1f - fade to Color.Black, 1f to bottom), blendMode = BlendMode.DstIn)
                        }
                        .padding(4.dp)
                ) {
                    itemsIndexed(shown, key = { _, o -> o.id }) { index, option ->
                        OptionRow(option, query, selected.any { it.id == option.id }, index == active && focused) { active = index; toggle(option) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Avatar(name: String, size: Int) {
    val parts = name.trim().split(' ').filter { it.isNotEmpty() }
    val initials = (parts.firstOrNull()?.take(1).orEmpty() + (if (parts.size > 1) parts.last().take(1) else "")).uppercase()
    Box(Modifier.size(size.dp).clip(CircleShape).background(Initials[abs(name.hashCode()) % Initials.size]), contentAlignment = Alignment.Center) {
        Text(initials, style = if (size > 28) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun Chip(token: TokenOption, onRemove: () -> Unit) {
    val scale = remember { Animatable(0.7f) }
    LaunchedEffect(Unit) { scale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 600f)) }
    Row(
        Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }.clip(CircleShape).background(LibrarySage).padding(start = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(token.title, 26)
        Text(token.title, style = MaterialTheme.typography.labelLarge, color = LibraryForestDeep, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 7.dp).widthIn(max = 190.dp))
        Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClickLabel = "Tirar ${token.title}", onClick = onRemove), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Close, contentDescription = "Tirar ${token.title}", tint = LibraryForestDeep, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun OptionRow(option: TokenOption, query: String, chosen: Boolean, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) LibrarySurfaceAlt else Color.Transparent)
            .clickable(enabled = option.enabled || chosen, onClick = onClick)
            .semantics { selected = chosen }
            .heightIn(min = 52.dp)
            .graphicsLayer { alpha = if (option.enabled || chosen) 1f else 0.6f }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(option.title, 34)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            val range = matchRange(query, option.title)
            Text(
                buildAnnotatedString {
                    append(option.title)
                    if (range != null && range.last < option.title.length) addStyle(SpanStyle(background = LibrarySageStrong, color = LibraryForestDeep), range.first, range.last + 1)
                },
                style = MaterialTheme.typography.bodyLarge, color = LibraryInk, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (option.detail.isNotBlank()) Text(option.detail, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        option.alert?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = StatusBorrowedAmberText, modifier = Modifier.padding(end = 8.dp)) }
        if (chosen) Icon(Icons.Filled.Check, contentDescription = null, tint = LibraryForest, modifier = Modifier.size(20.dp))
    }
}
