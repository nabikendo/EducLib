package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/*
 * Gerador de tons em OKLCH: luminosidade, croma e matiz separados. Com a mesma luminosidade, o azul
 * e o amarelo parecem igualmente claros, então um tema inteiro sai de um único matiz sem que uma
 * das cores fique ilegível. O croma é reduzido até a cor caber no sRGB.
 */
internal fun oklch(lightness: Double, chroma: Double, hueDegrees: Double): Color {
    var low = 0.0
    var high = chroma
    if (linearRgb(lightness, chroma, hueDegrees).all { it in -0.0005..1.0005 }) low = chroma
    else repeat(16) {
        val mid = (low + high) / 2
        if (linearRgb(lightness, mid, hueDegrees).all { v -> v in -0.0005..1.0005 }) low = mid else high = mid
    }
    val (r, g, b) = linearRgb(lightness, low, hueDegrees).map { toSrgb(it.coerceIn(0.0, 1.0)).toFloat() }
    return Color(r, g, b)
}

private fun linearRgb(lightness: Double, chroma: Double, hueDegrees: Double): List<Double> {
    val h = hueDegrees * PI / 180
    val a = chroma * cos(h)
    val b = chroma * sin(h)
    val l = (lightness + 0.3963377774 * a + 0.2158037573 * b).pow(3)
    val m = (lightness - 0.1055613458 * a - 0.0638541728 * b).pow(3)
    val s = (lightness - 0.0894841775 * a - 1.2914855480 * b).pow(3)
    return listOf(
        4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
        -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
        -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
    )
}

private fun toSrgb(v: Double) = if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1 / 2.4) - 0.055
private fun toLinear(v: Float) = if (v <= 0.04045f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)

/** Contraste WCAG entre duas cores opacas (1 a 21). */
fun contrastRatio(a: Color, b: Color): Double {
    fun luminance(c: Color) = 0.2126 * toLinear(c.red) + 0.7152 * toLinear(c.green) + 0.0722 * toLinear(c.blue)
    val la = luminance(a)
    val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/**
 * A mesma cor, escurecida ou clareada só o necessário para ter contraste [min] com todos os [others].
 * Serve para as cores do papel de parede: o Android não garante que elas sejam legíveis aqui.
 */
fun Color.readableWith(others: List<Color>, min: Double = 4.5): Color {
    fun worst(c: Color) = others.minOf { contrastRatio(c, it) }
    if (worst(this) >= min) return this
    // Vai para o lado que mais contrasta com o conjunto.
    val target = if (worst(Color.Black) >= worst(Color.White)) Color.Black else Color.White
    for (step in 1..50) {
        val candidate = lerp(this, target, step / 50f)
        if (worst(candidate) >= min) return candidate
    }
    return target
}
