package com.example.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.data.BackupCrypto
import com.example.security.AppLock
import com.example.ui.theme.*

/** Tudo de aparência numa tela só: estilo, claro ou escuro, tamanho da letra, cor e transparência. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThemePage() {
    val context = LocalContext.current
    val current = EducColors.current
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Row(Modifier.height(IntrinsicSize.Max).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppStyle.entries.forEach { style ->
                PreviewCard(style.label, style.description, Appearance.style == style, { Appearance.setStyle(context, style) }) {
                    StylePreview(style, EducColors.palette(Appearance.accent, current.isDark, style == AppStyle.EXPRESSIVE))
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoiceGroup(AppMode.entries.map { it.label }, Appearance.mode.ordinal) { Appearance.setMode(context, AppMode.entries[it]) }
            Text(
                "Auto segue o Android. AMOLED é preto puro no fundo: em tela AMOLED gasta menos bateria.",
                style = MaterialTheme.typography.bodySmall, color = LibraryMuted,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
        TextSizeGroup()
        SettingsGroup(
            title = "Cor",
            footer = if (Appearance.systemColorsAvailable) "“Do sistema” usa as cores do papel de parede do Android." else null
        ) {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(Modifier.selectableGroup().padding(8.dp)) {
                EducAccent.entries.forEach { accent ->
                    Swatch(
                        accent.label, EducColors.palette(accent, current.isDark, isExpressive),
                        !Appearance.systemColors && Appearance.accent == accent
                    ) { Appearance.setAccent(context, accent) }
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    val s = if (current.isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                    Swatch("Do sistema", Appearance.fromScheme(current, s), Appearance.systemColors) { Appearance.useSystemColors(context) }
                }
            }
        }
        if (!isExpressive) SettingsGroup(footer = "Deixa as barras opacas. Na economia de bateria isso já acontece sozinho.") {
            SwitchRow("Reduzir transparência", Appearance.reduceTransparency) { Appearance.setReduceTransparency(context, it) }
        }
    }
}

/**
 * Tamanho da letra. Cada opção aparece no próprio tamanho, comparada com a atual, para a escolha se fazer
 * olhando. Trocar recria a tela, porque a escala vem da configuração da Activity (veja Appearance.withTextSize);
 * a página aberta e o que estava digitado voltam pelo rememberSaveable.
 */
@Composable
internal fun TextSizeGroup() {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val current = Appearance.textSize
    SettingsGroup(
        title = "Tamanho da letra",
        footer = "Vale para o app inteiro e soma com o tamanho de letra dos ajustes do Android."
    ) {
        Column(Modifier.selectableGroup()) {
            TextSize.entries.forEachIndexed { index, size ->
                if (index > 0) GroupDivider()
                val selected = current == size
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = selected, role = Role.RadioButton) {
                            if (!selected) {
                                Appearance.setTextSize(context, size)
                                activity?.recreate()
                            }
                        }
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val body = MaterialTheme.typography.bodyLarge
                    val ratio = size.scale / current.scale
                    Text(
                        size.label,
                        style = body.copy(
                            fontSize = if (body.fontSize.isSp) body.fontSize * ratio else body.fontSize,
                            lineHeight = if (body.lineHeight.isSp) body.lineHeight * ratio else body.lineHeight
                        ),
                        color = LibraryInk,
                        modifier = Modifier.weight(1f)
                    )
                    RadioButton(selected = selected, onClick = null)
                }
            }
        }
    }
}

/** Onde fica o menu do tablet. Troca na hora, com esta tela aberta. */
@Composable
internal fun MenuPlaceGroup(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier) {
        Text(
            "Menu do tablet", style = MaterialTheme.typography.labelLarge, color = LibraryMuted,
            modifier = Modifier.padding(start = 16.dp, bottom = 6.dp).semantics { heading() }
        )
        Row(Modifier.height(IntrinsicSize.Max).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PreviewCard("Embaixo", "Uma barra, como no celular.", !AppPrefs.sideMenu, { AppPrefs.setSideMenu(context, false) }) { MenuPreview(side = false) }
            PreviewCard("Ao lado", "Uma coluna à esquerda.", AppPrefs.sideMenu, { AppPrefs.setSideMenu(context, true) }) { MenuPreview(side = true) }
        }
    }
}

/** Uma opção que se escolhe pela miniatura. */
@Composable
private fun RowScope.PreviewCard(title: String, description: String, active: Boolean, onClick: () -> Unit, preview: @Composable () -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(EducShapes.group)
            .background(LibrarySurface)
            .selectable(selected = active, role = Role.RadioButton, onClick = onClick)
            .border(3.dp, if (active) LibraryForest else Color.Transparent, EducShapes.group)
            .padding(14.dp)
    ) {
        preview()
        Text(title, style = MaterialTheme.typography.titleMedium, color = LibraryInk, modifier = Modifier.padding(top = 12.dp))
        Text(description, style = MaterialTheme.typography.bodySmall, color = LibraryMuted, modifier = Modifier.padding(top = 2.dp))
    }
}

/** Miniatura do Acervo no tablet, com o menu embaixo ou ao lado, no estilo em uso. */
@Composable
private fun MenuPreview(side: Boolean) {
    val p = EducColors.current
    val solid = isExpressive
    Box(
        Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(12.dp)).drawBehind {
            val u = size.width / 100f
            val h = size.height
            fun bar(x: Float, y: Float, w: Float, t: Float, c: Color, r: Float = t / 2) = drawRoundRect(c, Offset(x * u, y), Size(w * u, t), CornerRadius(r))
            drawRect(p.paper)
            val left = if (side) 31f else 6f
            bar(left, h * .10f, 24f, h * .08f, p.ink)
            val covers = listOf(Color(0xFFB4532A), Color(0xFF1D5FA8), Color(0xFFD9A441), Color(0xFF6A3F86), Color(0xFF2F7D5B), Color(0xFF8C2F39))
            val count = if (side) 5 else 6
            val step = (94f - left) / count
            repeat(count) { i -> bar(left + i * step, h * .28f, step * .78f, h * .42f, covers[i], 3.dp.toPx()) }
            val menu = if (p.isDark) p.surfaceAlt else p.surface
            val edge = if (p.isDark) Color.White.copy(alpha = .3f) else Color.Black.copy(alpha = .14f)
            fun dot(i: Int, center: Offset) = drawCircle(if (i == 0) p.accent else p.ink.copy(alpha = .7f), h * .028f, center)
            if (side) {
                val (x, y, w, t) = if (solid) listOf(0f, 0f, 25f * u, h) else listOf(3f * u, h * .06f, 22f * u, h * .88f)
                drawRoundRect(menu, Offset(x, y), Size(w, t), CornerRadius(if (solid) 0f else h * .1f))
                if (!solid) drawRoundRect(edge, Offset(x, y), Size(w, t), CornerRadius(h * .1f), Stroke(1.dp.toPx()))
                repeat(4) { i ->
                    val line = h * (.26f + i * .16f)
                    dot(i, Offset(7.5f * u, line))
                    bar(10.5f, line - h * .02f, 10f, h * .04f, p.ink.copy(alpha = if (i == 0) 1f else .55f))
                }
            } else {
                val t = h * .17f
                val y = if (solid) h - t else h * .77f
                val (x, w) = if (solid) 0f to size.width else 27f * u to 46f * u
                drawRoundRect(menu, Offset(x, y), Size(w, t), CornerRadius(if (solid) 0f else t / 2))
                if (!solid) {
                    drawRoundRect(edge, Offset(x, y), Size(w, t), CornerRadius(t / 2), Stroke(1.dp.toPx()))
                    drawCircle(p.accent, t * .44f, Offset(x + w + t * .75f, y + t / 2))
                }
                repeat(4) { i -> dot(i, Offset((33f + i * 11.3f) * u, y + t / 2)) }
            }
        }
    )
}

/** Miniatura do acervo em cada estilo: a escolha se faz olhando, não lendo. */
@Composable
private fun StylePreview(style: AppStyle, p: EducPalette) {
    val glass = style == AppStyle.VIDRO
    Box(
        Modifier.fillMaxWidth().height(116.dp).clip(RoundedCornerShape(12.dp)).drawBehind {
            val u = size.width / 100f
            val h = size.height
            fun bar(x: Float, y: Float, w: Float, t: Float, c: Color, r: Float = t / 2) =
                drawRoundRect(c, Offset(x * u, y), Size(w * u, t), CornerRadius(r))
            drawRect(p.paper)
            bar(7f, h * .09f, if (glass) 34f else 46f, h * if (glass) .07f else .10f, p.ink)
            val covers = listOf(Color(0xFFB4532A), Color(0xFF1D5FA8), Color(0xFFD9A441), Color(0xFF6A3F86))
            repeat(4) { i ->
                val x = 7f + (i % 2) * 45f
                val y = h * (.27f + (i / 2) * .37f)
                bar(x, y, 41f, h * .32f, p.surface, if (glass) 5.dp.toPx() else 10.dp.toPx())
                bar(x + 4f, y + h * .05f, 10f, h * .22f, covers[i], 2.dp.toPx())
                bar(x + 18f, y + h * .08f, 18f, h * .045f, p.ink)
                bar(x + 18f, y + h * .17f, 12f, h * .04f, p.muted)
            }
            val top = h * .79f
            if (glass) {
                bar(9f, top, 82f, h * .16f, p.surface.copy(alpha = .78f))
                drawRoundRect(if (p.isDark) Color.White.copy(alpha = .3f) else Color.Black.copy(alpha = .14f), Offset(9f * u, top), Size(82f * u, h * .16f), CornerRadius(h * .08f), Stroke(1.dp.toPx()))
                bar(11f, top + h * .025f, 20f, h * .11f, p.ink.copy(alpha = .12f))
            } else {
                drawRect(p.surface, Offset(0f, top), Size(size.width, h - top))
                bar(8f, top + h * .04f, 21f, h * .12f, p.accentSoftStrong)
            }
            repeat(4) { i -> drawCircle(if (i == 0) p.accent else p.ink.copy(alpha = .7f), h * .025f, Offset((if (glass) 21f + i * 19.3f else 18.5f + i * 21f) * u, top + h * if (glass) .08f else .10f)) }
        }
    )
}

@Composable
private fun Swatch(label: String, p: EducPalette, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(88.dp).clip(RoundedCornerShape(16.dp)).selectable(selected = selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 8.dp)
    ) {
        Box(
            Modifier.size(48.dp).border(3.dp, if (selected) p.accent else Color.Transparent, CircleShape).padding(6.dp).clip(CircleShape).background(p.accent),
            contentAlignment = Alignment.Center
        ) { if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = p.onAccent, modifier = Modifier.size(20.dp)) }
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = LibraryInk, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
internal fun SwitchRow(title: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }.semantics(mergeDescendants = true) {}.heightIn(min = 60.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) LibraryInk else LibraryMuted, modifier = Modifier.weight(1f))
        EducSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun SecurityPage() {
    val context = LocalContext.current
    val activity = LocalActivity.current as? FragmentActivity
    val available = AppLock.isAvailable(context)
    var problem by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsGroup(
            footer = "Pede a digital, o rosto ou o PIN deste aparelho ao abrir e depois de 1 minuto fora do app. Os dados também somem da lista de apps recentes."
        ) {
            SwitchRow("Pedir para abrir o EducLib", AppLock.enabled, enabled = activity != null && (available || AppLock.enabled)) { value ->
                problem = null
                activity?.let { AppLock.change(it, value) { reason -> problem = reason } }
            }
        }
        SettingsGroup(
            footer = "Esconde o conteúdo na lista de apps recentes e bloqueia captura de tela, mesmo sem o bloqueio do app. Começa desligado: ligue se o aparelho é compartilhado."
        ) {
            SwitchRow("Privacidade na tela", AppPrefs.privacyScreen) { AppPrefs.setPrivacyScreen(context, it) }
        }
        if (!available) {
            EducNotice("Este aparelho não tem PIN, padrão nem senha. Crie um nos ajustes do Android para usar o bloqueio.", icon = Icons.Outlined.Lock)
            TextButton(onClick = { runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)) } }) { Text("Abrir ajustes do Android") }
        }
        problem?.let { EducNotice(it, danger = true) }
    }
}

@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit, visible: Boolean, note: String? = null, error: Boolean = false) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = LibraryMuted, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        OutlinedTextField(
            value = value, onValueChange = onChange, singleLine = true, isError = error,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            supportingText = note?.let { { Text(it) } }, shape = EducShapes.group,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
        )
    }
}

@Composable
internal fun NewPasswordDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val short = password.length < BackupCrypto.MIN_PASSWORD
    val different = repeated.isNotEmpty() && repeated != password
    EducDialog(
        onDismiss = onDismiss,
        title = "Senha da cópia",
        subtitle = "Anote em lugar seguro. Sem ela, ninguém abre este arquivo, nem você.",
        maxWidth = 460.dp,
        actions = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(onClick = { onConfirm(password) }, enabled = !short && repeated == password, shape = EducShapes.control) { Text("Escolher onde salvar") }
        }
    ) {
        PasswordField("Senha", password, { password = it }, visible, "Pelo menos ${BackupCrypto.MIN_PASSWORD} caracteres. Três palavras juntas funcionam bem.")
        PasswordField("Repita a senha", repeated, { repeated = it }, visible, if (different) "As senhas estão diferentes." else null, different)
        SwitchRow("Mostrar senha", visible) { visible = it }
    }
}

@Composable
internal fun OpenPasswordDialog(working: Boolean, problem: String?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    EducDialog(
        onDismiss = onDismiss,
        title = "Abrir cópia protegida",
        subtitle = "Digite a senha criada quando a cópia foi salva.",
        maxWidth = 460.dp,
        actions = {
            TextButton(onClick = onDismiss, enabled = !working) { Text("Cancelar") }
            Button(onClick = { onConfirm(password) }, enabled = !working && password.isNotEmpty(), shape = EducShapes.control) { Text(if (working) "Abrindo…" else "Abrir") }
        }
    ) { PasswordField("Senha", password, { password = it }, visible = false, note = problem, error = problem != null) }
}
