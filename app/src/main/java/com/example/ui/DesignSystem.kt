package com.example.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LibraryForest
import com.example.ui.theme.LibraryForestDeep
import com.example.ui.theme.LibraryInk
import com.example.ui.theme.LibraryMuted
import com.example.ui.theme.LibraryOutline
import com.example.ui.theme.LibrarySage
import com.example.ui.theme.LibrarySurface
import com.example.ui.theme.LibrarySurfaceAlt

/** Formas que mudam com o estilo: no Expressive, botões em pílula e cartões mais arredondados. */
object EducShapes {
    private val expressive get() = com.example.ui.theme.Appearance.style == com.example.ui.theme.AppStyle.EXPRESSIVE
    val control: androidx.compose.ui.graphics.Shape get() = if (expressive) CircleShape else RoundedCornerShape(14.dp)
    val card: androidx.compose.ui.graphics.Shape get() = if (expressive) RoundedCornerShape(28.dp) else RoundedCornerShape(18.dp)
    val group: androidx.compose.ui.graphics.Shape get() = if (expressive) RoundedCornerShape(24.dp) else RoundedCornerShape(16.dp)
}

/** Cartões são conteúdo, e conteúdo é opaco nos dois estilos: o vidro fica só nas barras. */
val LibraryCardSurface: Color get() = LibrarySurface

internal val isExpressive: Boolean get() = com.example.ui.theme.Appearance.style == com.example.ui.theme.AppStyle.EXPRESSIVE

/** Espera curta: no Expressive, a forma que se transforma; no Liquid Glass, o anel fino. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EducLoading(modifier: Modifier = Modifier, size: Dp = 24.dp, color: Color = MaterialTheme.colorScheme.primary) {
    if (isExpressive) androidx.compose.material3.LoadingIndicator(modifier = modifier.size(size * 1.4f), color = color)
    else androidx.compose.material3.CircularProgressIndicator(modifier = modifier.size(size), color = color, strokeWidth = 2.dp)
}

/** Download sem porcentagem conhecida: a onda que corre no Expressive, a linha no Liquid Glass. */
@Composable
internal fun DownloadLine(modifier: Modifier = Modifier) {
    if (isExpressive) androidx.compose.material3.LinearWavyProgressIndicator(modifier.fillMaxWidth())
    else androidx.compose.material3.LinearProgressIndicator(modifier = modifier.fillMaxWidth())
}

// ---------------------------------------------------------------------------------------------
// Estrutura das telas
// ---------------------------------------------------------------------------------------------

/**
 * Título de tela. Uma linha de título, uma de apoio no máximo. O título repete o nome da aba,
 * sem "&" e sem frases: quem está no Acervo já sabe o que é o Acervo.
 */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = LibraryInk,
                maxLines = 1,
                // Com letra grande ou botões ao lado, o título encolhe um pouco antes de ser cortado.
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
                    minFontSize = MaterialTheme.typography.headlineLarge.fontSize * 0.6f, maxFontSize = MaterialTheme.typography.headlineLarge.fontSize
                ),
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LibraryMuted,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/** Campo de busca preenchido, sem rótulo flutuante: o texto de apoio diz o que buscar. */
@Composable
fun EducSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Outlined.Clear, contentDescription = "Limpar busca")
                }
            }
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = EducShapes.control,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = LibrarySurfaceAlt,
            unfocusedContainerColor = LibrarySurfaceAlt,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            focusedLeadingIconColor = LibraryForest,
            unfocusedLeadingIconColor = LibraryMuted,
            unfocusedPlaceholderColor = LibraryMuted,
            focusedPlaceholderColor = LibraryMuted,
            cursorColor = LibraryForest
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)
    )
}

/** Filtro em forma de pílula. Todas as telas usam este, para o mesmo gesto ter a mesma cara. */
@Composable
fun EducFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // No Expressive a pílula selecionada muda de forma e ganha a cor cheia; no outro estilo, só o fundo.
    val corner by androidx.compose.animation.core.animateIntAsState(if (isExpressive && !selected) 28 else 50, label = "forma do filtro")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(percent = corner),
        color = if (!selected) LibrarySurfaceAlt else if (isExpressive) LibraryForest else LibrarySage,
        contentColor = if (!selected) LibraryMuted else if (isExpressive) com.example.ui.theme.LibraryOnAccent else LibraryForestDeep,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics { role = Role.Tab; this.selected = selected }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun EducFilterRow(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String? = null,
    labelFor: (String) -> String = { it }
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { option ->
            EducFilterPill(
                label = labelFor(option),
                selected = option == selected,
                onClick = { onSelect(option) },
                modifier = if (tagPrefix != null) Modifier.testTag(tagPrefix + option) else Modifier
            )
        }
    }
}

/** Estado vazio: ícone discreto, título em tinta, uma frase e, se houver, uma única ação. */
@Composable
fun EducEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.size(56.dp).clip(CircleShape).background(LibrarySurfaceAlt),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = LibraryMuted, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = LibraryInk, textAlign = TextAlign.Center)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = LibraryMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp)
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onAction,
                shape = EducShapes.control,
                colors = ButtonDefaults.buttonColors(containerColor = LibraryForest),
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(actionLabel) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Lista agrupada (Ajustes)
// ---------------------------------------------------------------------------------------------

/** Grupo de linhas sobre um cartão branco, com título acima e nota abaixo, como em Ajustes do iOS. */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = LibraryMuted,
                modifier = Modifier.padding(start = 16.dp, bottom = 6.dp).semantics { heading() }
            )
        }
        Surface(
            shape = EducShapes.group,
            color = LibraryCardSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = content)
        }
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = LibraryMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp)
            )
        }
    }
}

/** No Expressive as linhas são peças separadas por um vão na cor do fundo; no outro, um fio recuado. */
@Composable
fun GroupDivider(inset: Dp = 16.dp) {
    if (isExpressive) HorizontalDivider(thickness = 3.dp, color = com.example.ui.theme.LibraryPaper)
    else HorizontalDivider(modifier = Modifier.padding(start = inset), thickness = 0.5.dp, color = LibraryOutline)
}

@Composable
fun SettingsDivider() {
    GroupDivider(inset = 60.dp)
}

@Composable
private fun TitleAndValue(modifier: Modifier, title: @Composable () -> Unit, subtitle: @Composable () -> Unit, value: @Composable () -> Unit) =
    androidx.compose.ui.layout.Layout(contents = listOf(title, subtitle, value), modifier = modifier) { (titles, subtitles, values), constraints ->
        val gap = 12.dp.roundToPx()
        val width = constraints.maxWidth
        val label = titles.single()
        val now = values.firstOrNull()
        val nowWidth = now?.maxIntrinsicWidth(androidx.compose.ui.unit.Constraints.Infinity) ?: 0
        val beside = now != null && label.maxIntrinsicWidth(androidx.compose.ui.unit.Constraints.Infinity) + gap + nowWidth <= width
        val text = androidx.compose.ui.unit.Constraints(maxWidth = if (beside) width - gap - nowWidth else width)
        val column = (listOf(label) + subtitles + if (beside) emptyList() else listOfNotNull(now)).map { it.measure(text) }
        val side = if (beside) now!!.measure(androidx.compose.ui.unit.Constraints(maxWidth = nowWidth)) else null
        val textHeight = column.sumOf { it.height }
        val height = maxOf(textHeight, side?.height ?: 0, constraints.minHeight)
        layout(width, height) {
            var y = (height - textHeight) / 2
            column.forEach { it.placeRelative(0, y); y += it.height }
            side?.placeRelative(width - side.width, (height - side.height) / 2)
        }
    }

/**
 * Linha de ajuste: ícone monocromático, título, valor atual à direita e seta quando abre outra
 * tela. Quando o título e o valor não cabem lado a lado, o valor desce, para nenhuma palavra ser
 * partida. [trailing] substitui o valor e a seta, por exemplo para um interruptor.
 */
@Composable
fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    subtitle: String? = null,
    selected: Boolean = false,
    destructive: Boolean = false,
    showChevron: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val rowModifier = modifier
        .fillMaxWidth()
        .then(if (selected) Modifier.background(LibrarySage) else Modifier)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .defaultMinSize(minHeight = 56.dp)
        .padding(horizontal = 16.dp, vertical = 10.dp)
    Row(modifier = rowModifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(if (isExpressive) 40.dp else 30.dp)
                .clip(if (isExpressive) CircleShape else RoundedCornerShape(8.dp))
                .background(if (isExpressive) com.example.ui.theme.LibrarySageStrong else LibraryForest),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, contentDescription = null,
                tint = if (isExpressive) LibraryForestDeep else com.example.ui.theme.LibraryOnAccent,
                modifier = Modifier.size(if (isExpressive) 21.dp else 18.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        TitleAndValue(
            Modifier.weight(1f),
            title = { Text(title, style = MaterialTheme.typography.bodyLarge, color = if (destructive) com.example.ui.theme.StatusOverdueRedText else LibraryInk) },
            subtitle = { if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LibraryMuted) },
            value = { if (value != null && trailing == null) Text(value, style = MaterialTheme.typography.bodyMedium, color = LibraryMuted) }
        )
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        } else {
            if (onClick != null && showChevron) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = LibraryMuted.copy(alpha = 0.7f),
                    modifier = Modifier.padding(start = 4.dp).size(20.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Formulários
// ---------------------------------------------------------------------------------------------

/**
 * Campo de formulário com o rótulo fixo acima (e não flutuando dentro da borda): o rótulo continua
 * visível enquanto a pessoa digita, e o texto de exemplo some ao preencher.
 */
@Composable
fun EducField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    isError: Boolean = false,
    supportingText: String? = null,
    enabled: Boolean = true,
    container: Color = LibrarySurface,
    trailing: (@Composable () -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = LibraryMuted,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = if (placeholder != null) {
                { Text(placeholder, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            } else null,
            trailingIcon = trailing,
            singleLine = singleLine,
            minLines = minLines,
            enabled = enabled,
            isError = isError,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
            textStyle = MaterialTheme.typography.bodyLarge,
            shape = EducShapes.control,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = container,
                unfocusedContainerColor = container,
                disabledContainerColor = LibrarySurfaceAlt.copy(alpha = 0.5f),
                errorContainerColor = container,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = com.example.ui.theme.StatusOverdueRedText,
                unfocusedPlaceholderColor = LibraryMuted.copy(alpha = 0.8f),
                focusedPlaceholderColor = LibraryMuted.copy(alpha = 0.8f),
                cursorColor = LibraryForest
            ),
            modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)
        )
        if (supportingText != null) {
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) com.example.ui.theme.StatusOverdueRedText else LibraryMuted,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
        }
    }
}

/** Título de seção de formulário, acima de um grupo de campos. */
@Composable
fun FormSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = LibraryMuted,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp).semantics { heading() }
    )
}

// ---------------------------------------------------------------------------------------------
// Diálogos
// ---------------------------------------------------------------------------------------------

/**
 * Casca dos diálogos do app: título em tinta, uma linha de apoio, conteúdo que rola e uma fileira de
 * ações no rodapé (a ação principal por último, à direita). O fundo é opaco: diálogo é camada de
 * texto, e o vidro fica só nas barras (liquid-glass.md › The two layers).
 */
@Composable
fun EducDialog(
    onDismiss: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    maxWidth: Dp = 560.dp,
    headerTrailing: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val frosted = rememberDialogBlur()
        AppKeyboardHost(dialog = true) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = if (frosted) LibrarySurface.copy(alpha = 0.90f) else LibrarySurface,
            border = if (frosted) androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = if (com.example.ui.theme.EducColors.current.isDark) 0.16f else 0.7f)) else null,
            shadowElevation = 6.dp,
            // O diálogo encolhe e sobe com o teclado: os botões do rodapé nunca ficam atrás dele.
            modifier = modifier
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.88f).dp)
        ) {
            Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = LibraryInk,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LibraryMuted,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                    if (headerTrailing != null) headerTrailing()
                }
                Spacer(Modifier.height(16.dp))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    content = content
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )
            }
        }
        }
    }
}

/**
 * No estilo de vidro, desfoca a tela atrás do diálogo quando o Android permite. O fundo do diálogo continua
 * quase cheio, porque há texto comprido em cima dele.
 */
@Composable
private fun rememberDialogBlur(): Boolean {
    val view = androidx.compose.ui.platform.LocalView.current
    val opaque = rememberOpaqueGlass() || isExpressive
    val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
    val able = !opaque && window != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && window.windowManager.isCrossWindowBlurEnabled
    if (able) androidx.compose.runtime.LaunchedEffect(window) {
        window!!.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) window.attributes = window.attributes.apply { blurBehindRadius = 60 }
        window.setDimAmount(0.28f)
    }
    return able
}

/** Aviso em linha dentro de formulários e diálogos: ícone, texto, cor de situação. */
@Composable
fun EducNotice(
    text: String,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val fg = if (danger) com.example.ui.theme.StatusOverdueRedText else LibraryForestDeep
    val bg = if (danger) com.example.ui.theme.StatusOverdueRedBg else LibrarySage
    Row(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg).padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = fg)
    }
}
