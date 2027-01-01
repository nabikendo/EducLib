package com.example.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.glass.GLASS_LENS
import com.example.glass.GlassEffects
import com.example.glass.liquidGlass
import com.example.ui.theme.Appearance
import com.example.ui.theme.EducColors
import com.example.ui.theme.EducPalette

typealias GlassState = com.example.glass.GlassState

/*
 * Vidro no Android. 13 ou mais novo: desfoque e lente. 12: só o desfoque. Antes disso, na economia de
 * bateria, com texto de alto contraste ou com "Reduzir transparência": superfície opaca.
 */
private val AndroidGlass = GlassEffects { s ->
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) null
    else {
        val blur = RenderEffect.createBlurEffect(s.blur, s.blur, Shader.TileMode.CLAMP)
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shader = RuntimeShader(GLASS_LENS).apply {
                setFloatUniform("size", s.size.width, s.size.height)
                setFloatUniform("pad", s.pad); setFloatUniform("radius", s.radius); setFloatUniform("edge", s.edge); setFloatUniform("bend", s.bend)
            }
            RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"), blur)
        } else blur
        effect.asComposeRenderEffect()
    }
}

@Composable
fun Modifier.glass(
    state: GlassState, shape: Shape, elevation: Dp = 14.dp, tint: Color = Color.Unspecified, veil: Float? = null,
    palette: EducPalette = EducColors.current, opaque: Boolean = rememberOpaqueGlass()
): Modifier = liquidGlass(state, shape, opaque, AndroidGlass, elevation, tint, veil, palette)

/** true quando a barra deve ser opaca, por escolha da pessoa ou por condição do aparelho. */
@Composable
internal fun rememberOpaqueGlass(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var saving by remember { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: android.content.Intent?) {
                saving = power?.isPowerSaveMode == true
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context, receiver, android.content.IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    val highContrast = remember(context) {
        Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1
    }
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || saving || highContrast || Appearance.reduceTransparency || AppPrefs.economy
}

/** A mesma tela por baixo do vidro, no formato dos efeitos de LiquidExtras. */
@Composable
internal fun GlassState.page(tint: Color = Color.Transparent): GlassPage {
    val paper = tint.compositeOver(EducColors.current.paper)
    return remember(this, paper) { GlassPage(sourceLayer, paper) { sourceOrigin } }
}

/** true quando dá para usar os efeitos do Android 13: o vidro está ligado e o aparelho tem os sombreadores. */
@Composable
internal fun rememberLiquid(): Boolean = !rememberOpaqueGlass() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** Os efeitos que se mexem respeitam também "Reduzir movimento". */
@Composable
internal fun rememberLiquidMotion(): Boolean {
    val context = LocalContext.current
    return rememberLiquid() && !AppPrefs.motionReduced(context)
}
