package com.example.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.glass.GLASS_LENS
import com.example.glass.GlassEffects
import com.example.glass.GlassState
import com.example.glass.liquidGlass
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

internal val LocalReduceTransparency = compositionLocalOf { false }

/** A mesma lente do Android, no motor gráfico do computador. Se a placa não aceitar o shader, a barra fica opaca. */
internal val DesktopGlassEffects = GlassEffects { s ->
    runCatching {
        val shader = RuntimeShaderBuilder(lens).apply {
            uniform("size", s.size.width, s.size.height)
            uniform("pad", s.pad); uniform("radius", s.radius); uniform("edge", s.edge); uniform("bend", s.bend)
        }
        ImageFilter.makeRuntimeShader(shader, "content", ImageFilter.makeBlur(s.blur, s.blur, FilterTileMode.CLAMP)).asComposeRenderEffect()
    }.getOrNull()
}
private val lens by lazy { RuntimeEffect.makeForShader(GLASS_LENS) }

@Composable
internal fun Modifier.glass(state: GlassState, shape: Shape, elevation: Dp = 14.dp): Modifier = liquidGlass(state, shape, LocalReduceTransparency.current, DesktopGlassEffects, elevation)
