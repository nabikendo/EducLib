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

/** Os dois estilos do app: vidro (inspirado no Liquid Glass da Apple) e Material 3 Expressive. */
enum class AppStyle(val label: String, val description: String) {
    VIDRO("Liquid Glass", "Barras de vidro que curvam a luz e o que passa por baixo"),
    EXPRESSIVE("Material 3 Expressive", "Cor em toda a tela, formas marcadas e movimento com mola")
}

enum class AppMode(val label: String) {
    SISTEMA("Automático"),
    CLARO("Claro"),
    ESCURO("Escuro")
}

/**
 * Preferências de aparência, guardadas no aparelho. Mudar qualquer uma reaplica a paleta na hora.
 * O modo automático segue o Android: a tela é recriada quando o sistema muda entre claro e escuro.
 */
object Appearance {
    private const val PREFS = "educlib_aparencia"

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

    val systemColorsAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        style = runCatching { AppStyle.valueOf(prefs.getString("estilo", null)!!) }.getOrDefault(AppStyle.VIDRO)
        mode = runCatching { AppMode.valueOf(prefs.getString("modo", null)!!) }.getOrDefault(AppMode.SISTEMA)
        accent = runCatching { EducAccent.valueOf(prefs.getString("cor", null)!!) }.getOrDefault(EducAccent.VERDE)
        systemColors = prefs.getBoolean("cores_sistema", false) && systemColorsAvailable
        reduceTransparency = prefs.getBoolean("sem_transparencia", false)
        apply(context)
    }

    fun setReduceTransparency(context: Context, value: Boolean) { reduceTransparency = value; save(context) }
    fun setStyle(context: Context, value: AppStyle) { style = value; save(context) }
    fun setMode(context: Context, value: AppMode) { mode = value; save(context) }
    fun setAccent(context: Context, value: EducAccent) { accent = value; systemColors = false; save(context) }
    fun useSystemColors(context: Context) { if (systemColorsAvailable) { systemColors = true; save(context) } }

    private fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("estilo", style.name)
            .putString("modo", mode.name)
            .putString("cor", accent.name)
            .putBoolean("cores_sistema", systemColors)
            .putBoolean("sem_transparencia", reduceTransparency)
            .apply()
        apply(context)
    }

    fun isDark(context: Context): Boolean = when (mode) {
        AppMode.CLARO -> false
        AppMode.ESCURO -> true
        AppMode.SISTEMA -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    fun apply(context: Context) {
        val dark = isDark(context)
        val base = EducColors.palette(accent, dark, expressive = style == AppStyle.EXPRESSIVE)
        EducColors.current = if (systemColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            fromScheme(base, if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context))
        } else base
    }

    /** Leva os papéis de cor do Material You para os nomes que as telas usam, garantindo a leitura. */
    internal fun fromScheme(base: EducPalette, s: ColorScheme): EducPalette {
        val paper = s.surfaceContainer
        val surface = if (base.isDark) s.surfaceContainerHigh else s.surfaceContainerLowest
        val surfaceAlt = s.surfaceContainerHighest
        val accent = s.primary.readableWith(listOf(s.onPrimary, surface, paper))
        return base.copy(
            accent = accent,
            onAccent = s.onPrimary,
            accentDeep = s.onSecondaryContainer.readableWith(listOf(s.secondaryContainer, s.primaryContainer)),
            accentSoft = s.secondaryContainer,
            accentSoftStrong = s.primaryContainer,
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
