package com.example.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.compositeOver

/**
 * Preferências de aparência, guardadas no aparelho. Mudar qualquer uma reaplica a paleta na hora.
 * O modo automático segue o Android: a tela é recriada quando o sistema muda entre claro e escuro.
 */
object Appearance {
    private const val PREFS = "educlib_aparencia"
    private const val TEXT_SIZE_KEY = "tamanho_letra"

    var style by mutableStateOf(AppStyle.VIDRO)
        private set
    var mode by mutableStateOf(AppMode.SISTEMA)
        private set
    var accent by mutableStateOf(EducAccent.VERDE)
        private set
    /** Cores do papel de parede (Material You), só no Android 12 ou mais novo. */
    var systemColors by mutableStateOf(false)
        private set

    /** Troca o vidro por superfícies opacas. O app faz isso sozinho na economia de bateria. */
    var reduceTransparency by mutableStateOf(false)
        private set

    /** Tamanho da letra do app inteiro. Vale ao recriar a tela: veja [withTextSize]. */
    var textSize by mutableStateOf(TextSize.DEFAULT)
        private set

    val systemColorsAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        style = runCatching { AppStyle.valueOf(prefs.getString("estilo", null)!!) }.getOrDefault(AppStyle.VIDRO)
        mode = runCatching { AppMode.valueOf(prefs.getString("modo", null)!!) }.getOrDefault(AppMode.SISTEMA)
        accent = runCatching { EducAccent.valueOf(prefs.getString("cor", null)!!) }.getOrDefault(EducAccent.VERDE)
        systemColors = prefs.getBoolean("cores_sistema", false) && systemColorsAvailable
        reduceTransparency = prefs.getBoolean("sem_transparencia", false)
        textSize = TextSize.fromName(prefs.getString(TEXT_SIZE_KEY, null))
        apply(context)
    }

    fun setReduceTransparency(context: Context, value: Boolean) { reduceTransparency = value; save(context) }
    fun setStyle(context: Context, value: AppStyle) { style = value; save(context) }
    fun setMode(context: Context, value: AppMode) { mode = value; save(context) }
    fun setAccent(context: Context, value: EducAccent) { accent = value; systemColors = false; save(context) }
    /** Salva o tamanho da letra. Quem chama recria a tela (Activity.recreate) para ele valer. */
    fun setTextSize(context: Context, value: TextSize) { textSize = value; save(context) }
    fun useSystemColors(context: Context) { if (systemColorsAvailable) { systemColors = true; save(context) } }

    private fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("estilo", style.name)
            .putString("modo", mode.name)
            .putString("cor", accent.name)
            .putBoolean("cores_sistema", systemColors)
            .putBoolean("sem_transparencia", reduceTransparency)
            .putString(TEXT_SIZE_KEY, textSize.name)
            .apply()
        apply(context)
    }

    /**
     * O contexto da Activity com a letra no tamanho escolhido, para usar em attachBaseContext.
     *
     * Muda a escala de fonte da configuração, e não um CompositionLocal: assim a escolha chega também aos
     * diálogos e menus, que abrem em janelas próprias e leem a densidade do contexto, não da tela de trás.
     * Multiplica a escala do sistema, e no tamanho normal devolve o contexto sem mudança nenhuma.
     */
    fun withTextSize(base: Context): Context {
        val size = TextSize.fromName(base.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TEXT_SIZE_KEY, null))
        if (size == TextSize.NORMAL) return base
        val config = Configuration(base.resources.configuration)
        config.fontScale = size.applyTo(config.fontScale)
        return base.createConfigurationContext(config)
    }

    fun isDark(context: Context): Boolean = when (mode) {
        AppMode.CLARO -> false
        AppMode.ESCURO, AppMode.AMOLED -> true
        AppMode.SISTEMA -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    fun apply(context: Context) { EducColors.current = palette(context, isDark(context)) }

    /** As cores escolhidas pela pessoa, no claro ou no escuro. Sobre a câmera é sempre o escuro. */
    fun palette(context: Context, dark: Boolean): EducPalette {
        val amoled = mode == AppMode.AMOLED
        val base = EducColors.palette(accent, dark, expressive = style == AppStyle.EXPRESSIVE, amoled = amoled)
        return if (systemColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val dynamic = fromScheme(base, if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context))
            // Cores do sistema com fundo preto puro: o AMOLED continua valendo.
            if (amoled) EducColors.amoledPalette(dynamic) else dynamic
        } else base
    }

    /** Leva os papéis de cor do Material You para os nomes que as telas usam, garantindo a leitura. */
    internal fun fromScheme(base: EducPalette, s: ColorScheme): EducPalette {
        val paper = s.surfaceContainer
        val surface = if (base.isDark) s.surfaceContainerHigh else s.surfaceContainerLowest
        val surfaceAlt = s.surfaceContainerHighest
        val accent = s.primary.readableWith(listOf(s.onPrimary, surface, paper))
        // Alguns aparelhos entregam um fundo de destaque forte, com letra branca. Aqui a mesma letra também aparece fora dele, sobre a tela,
        // onde sumiria: nesse caso o fundo vira um tom da tela, e a letra, a cor principal.
        val strong = listOf(s.secondaryContainer, s.primaryContainer).any { contrastRatio(it, surface) > 2.5 }
        val soft = if (strong) accent.copy(alpha = 0.18f).compositeOver(surface) else s.secondaryContainer
        val softStrong = if (strong) accent.copy(alpha = 0.28f).compositeOver(surface) else s.primaryContainer
        return base.copy(
            accent = accent,
            onAccent = s.onPrimary,
            accentDeep = (if (strong) accent else s.onSecondaryContainer).readableWith(listOf(soft, softStrong, surface, paper)),
            accentSoft = soft,
            accentSoftStrong = softStrong,
            paper = paper,
            surface = surface,
            surfaceAlt = surfaceAlt,
            ink = s.onSurface.readableWith(listOf(surface, paper, surfaceAlt), min = 7.0),
            muted = s.onSurfaceVariant.readableWith(listOf(surface, paper, surfaceAlt)),
            outline = s.outlineVariant,
            controlOutline = s.outline.readableWith(listOf(surface), min = 3.0),
            terracotta = s.tertiary.readableWith(listOf(surface, paper)),
            apricot = s.tertiaryContainer
        )
    }
}
