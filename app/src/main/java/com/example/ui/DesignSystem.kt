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

// ---------------------------------------------------------------------------------------------
// Liquid Glass
//
// O HIG separa duas camadas: o conteúdo (listas, capas, texto) e a camada funcional que flutua
// sobre ele (barra de abas, barra lateral, ações). O vidro só existe na camada funcional
// (liquid-glass.md › The two layers). Aqui o conteúdo é marcado com glassSource() e cada peça
// flutuante usa glass(), que desenha uma cópia desfocada do conteúdo que passa por baixo dela.
//
// O desfoque de fundo usa RenderEffect, disponível a partir do Android 12 (API 31). Antes disso,
// e quando o aparelho está no modo de economia de bateria, o vidro vira uma superfície quase
// opaca: a mesma hierarquia, sem transparência.
// ---------------------------------------------------------------------------------------------

@Stable
class GlassState internal constructor(internal val sourceLayer: GraphicsLayer) {
    internal var sourceOrigin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassState(): GlassState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassState(layer) }
}

/** Marca a camada de conteúdo que aparece (desfocada) por baixo do vidro. */
fun Modifier.glassSource(state: GlassState): Modifier = this
    .onGloballyPositioned { state.sourceOrigin = it.positionInWindow() }
    .drawWithContent {
        state.sourceLayer.record { this@drawWithContent.drawContent() }
        drawLayer(state.sourceLayer)
    }

object GlassDefaults {
    /** Preenchimento do vidro "regular": deixa o conteúdo aparecer sem perder o contraste do texto. */
    val Fill: Color get() = if (com.example.ui.theme.EducColors.current.isDark) Color(0xFF26251F).copy(alpha = 0.55f)
        else Color(0xFFFFFFFF).copy(alpha = 0.52f)
    val FillOpaque: Color get() = if (com.example.ui.theme.EducColors.current.isDark) Color(0xFF22211D).copy(alpha = 0.97f)
        else Color(0xFFFBFAF7).copy(alpha = 0.96f)
    val Highlight: Color get() = if (com.example.ui.theme.EducColors.current.isDark) Color.White.copy(alpha = 0.22f)
        else Color.White.copy(alpha = 0.95f)
    val Blur = 30.dp
}

/**
 * Fundo do estilo vidro: papel com duas ou três luzes suaves e dessaturadas, na cor de destaque.
 * É o que dá ao vidro algo para desfocar: sobre um fundo liso, o vidro some.
 */
fun Modifier.glassAmbience(): Modifier = this.drawBehind {
    val p = com.example.ui.theme.EducColors.current
    drawRect(p.paper)
    val w = size.width; val h = size.height; val r = maxOf(w, h)
    drawCircle(
        Brush.radialGradient(listOf(p.glowA.copy(alpha = 0.85f), Color.Transparent), center = Offset(w * 0.08f, h * 0.05f), radius = r * 0.55f),
        radius = r * 0.55f, center = Offset(w * 0.08f, h * 0.05f)
    )
    drawCircle(
        Brush.radialGradient(listOf(p.glowB.copy(alpha = 0.75f), Color.Transparent), center = Offset(w * 0.95f, h * 0.92f), radius = r * 0.5f),
        radius = r * 0.5f, center = Offset(w * 0.95f, h * 0.92f)
    )
    drawCircle(
        Brush.radialGradient(listOf(p.accentSoft.copy(alpha = 0.6f), Color.Transparent), center = Offset(w * 0.72f, h * 0.18f), radius = r * 0.3f),
        radius = r * 0.3f, center = Offset(w * 0.72f, h * 0.18f)
    )
}

/** Formas que mudam com o estilo: no Expressive, botões em pílula e cartões mais arredondados. */
object EducShapes {
    private val expressive get() = com.example.ui.theme.Appearance.style == com.example.ui.theme.AppStyle.EXPRESSIVE
    val control: androidx.compose.ui.graphics.Shape get() = if (expressive) CircleShape else RoundedCornerShape(14.dp)
    val card: androidx.compose.ui.graphics.Shape get() = if (expressive) RoundedCornerShape(28.dp) else RoundedCornerShape(18.dp)
    val group: androidx.compose.ui.graphics.Shape get() = if (expressive) RoundedCornerShape(24.dp) else RoundedCornerShape(16.dp)
}

/** Cor dos cartões: no estilo vidro, levemente translúcida sobre o fundo de luz; no Expressive, opaca. */
val LibraryCardSurface: Color get() {
    val p = com.example.ui.theme.EducColors.current
    return if (com.example.ui.theme.Appearance.style == com.example.ui.theme.AppStyle.VIDRO)
        p.surface.copy(alpha = if (p.isDark) 0.72f else 0.78f)
    else p.surface
}

/**
 * Vidro regular para uma peça da camada funcional. Texto e ícones sobre ele ficam em tinta
 * (monocromáticos), e a cor de destaque só aparece no item selecionado.
 */
@Composable
fun Modifier.glass(
    state: GlassState,
    shape: Shape,
    blur: Dp = GlassDefaults.Blur
): Modifier {
    val blurLayer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val blurPx = with(LocalDensity.current) { blur.toPx() }
    val hairline = with(LocalDensity.current) { 1.dp.toPx() }
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return this
        .onGloballyPositioned { origin = it.positionInWindow() }
        .drawWithContent {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply {
                when (outline) {
                    is Outline.Rectangle -> addRect(outline.rect)
                    is Outline.Rounded -> addRoundRect(outline.roundRect)
                    is Outline.Generic -> addPath(outline.path)
                }
            }
            if (canBlur) {
                blurLayer.renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                // Satura um pouco o que passa por baixo, como o material da Apple faz.
                blurLayer.colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.35f) })
                blurLayer.record(size = IntSize(size.width.toInt(), size.height.toInt())) {
                    val shift = origin - state.sourceOrigin
                    translate(-shift.x, -shift.y) { drawLayer(state.sourceLayer) }
                }
                clipPath(path) { drawLayer(blurLayer) }
            }
            drawPath(path, if (canBlur) GlassDefaults.Fill else GlassDefaults.FillOpaque)
            // Borda de luz: mais clara no alto, quase some embaixo.
            drawPath(
                path,
                Brush.verticalGradient(listOf(GlassDefaults.Highlight, GlassDefaults.Highlight.copy(alpha = 0.15f))),
                style = Stroke(width = hairline)
            )
            drawPath(path, Color(0x1A1B1B19), style = Stroke(width = hairline * 0.5f))
            drawContent()
        }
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
            focusedContainerColor = LibrarySurface,
            unfocusedContainerColor = LibrarySurfaceAlt.copy(alpha = 0.65f),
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
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) LibrarySage else LibrarySurfaceAlt.copy(alpha = 0.65f),
        contentColor = if (selected) LibraryForestDeep else LibraryMuted,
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

@Composable
fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 60.dp),
        thickness = 0.5.dp,
        color = LibraryOutline
    )
}

/**
 * Linha de ajuste: ícone monocromático, título, valor atual à direita e seta quando abre outra
 * tela. [trailing] substitui o valor e a seta, por exemplo para um interruptor.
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
            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(LibrarySage),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = LibraryForest, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (destructive) com.example.ui.theme.StatusOverdueRedText else LibraryInk
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LibraryMuted)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        } else {
            if (value != null) {
                Spacer(Modifier.width(12.dp))
                Text(value, style = MaterialTheme.typography.bodyMedium, color = LibraryMuted, maxLines = 1)
            }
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
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = LibrarySurface,
            shadowElevation = 6.dp,
            modifier = modifier
                .padding(horizontal = 16.dp, vertical = 24.dp)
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
