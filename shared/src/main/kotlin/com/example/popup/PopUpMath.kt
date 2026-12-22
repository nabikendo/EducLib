package com.example.popup

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Geometria de um livro pop-up visto de cima e de frente. As folhas giram em torno da lombada, que fica em
 * pé no fundo. Entre duas folhas há um cômodo: elas são as paredes, e o piso é um papel com um vinco da
 * lombada até o canto da frente. x vai para a direita, y para cima e z na direção de quem olha.
 */
internal data class V3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun times(k: Float) = V3(x * k, y * k, z * k)
    fun distance(o: V3) = sqrt((x - o.x) * (x - o.x) + (y - o.y) * (y - o.y) + (z - o.z) * (z - o.z))
}

/** Largura da folha é 1; a altura é esta. */
internal const val WALL = 1.12f
private const val PITCH = 32f * PI.toFloat() / 180f

internal fun screenX(p: V3) = p.x
internal fun screenY(p: V3) = -p.y * cos(PITCH) + p.z * sin(PITCH)

/**
 * Ângulo de uma folha, em graus, a partir de quem olha (negativo à esquerda). [x] é a distância da folha
 * até a página aberta: 0 é a parede esquerda dela e 1 a direita. As outras se empilham atrás, em leque.
 */
internal fun leafAngle(x: Float): Float = when {
    x <= -1f -> -105f + (x + 1f) * 7f
    x <= 0f -> -45f + x * 60f
    x <= 1f -> -45f + x * 90f
    x <= 2f -> 45f + (x - 1f) * 60f
    else -> 105f + (x - 2f) * 7f
}.coerceIn(-150f, 150f)

internal fun leafDirection(degrees: Float): V3 = (degrees * PI.toFloat() / 180f).let { V3(sin(it), 0f, cos(it)) }

/** Um cômodo do livro com a página em [page] (fracionária enquanto vira). */
internal class Spread(val index: Int, page: Float) {
    val leftAngle = leafAngle(index - page)
    val rightAngle = leafAngle(index + 1 - page)
    val left = leafDirection(leftAngle)
    val right = leafDirection(rightAngle)
    val opening = rightAngle - leftAngle
    val middle = (rightAngle + leftAngle) / 2

    /** 1 com a página aberta, 0 quando ela já está dobrada para o lado. */
    val openness: Float = ((opening - 62f) / 28f).coerceIn(0f, 1f)

    /**
     * Canto da frente do piso. O papel não estica: a distância dele às duas pontas das paredes é sempre 1 e
     * até a lombada, √2. Se a abertura diminui, o único lugar que atende às três é mais alto, e o piso dobra.
     */
    val corner: V3 = run {
        val half = opening / 2 * PI.toFloat() / 180f
        val reach = 1f / cos(half).coerceAtLeast(0.01f)
        val bisector = leafDirection(middle)
        V3(bisector.x * reach, sqrt((2f - reach * reach).coerceAtLeast(0f)), bisector.z * reach)
    }

    /** Ponto do papel do piso: acompanha a dobra, cada metade no seu lado do vinco. */
    fun onFloor(a: Float, b: Float): V3 = if (a >= b) left * (a - b) + corner * b else right * (b - a) + corner * a

    /** Ponto do cômodo: [a] ao longo da parede esquerda, [b] da direita, [y] de altura. Fecha junto com o papel. */
    fun at(a: Float, b: Float, y: Float) = V3(left.x * a + right.x * b, y, left.z * a + right.z * b)
}

/** Cômodos na ordem de pintura: os mais dobrados para trás primeiro. Só os vizinhos aparecem. */
internal fun spreadsToPaint(count: Int, page: Float): List<Spread> =
    (0 until count).map { Spread(it, page) }.filter { abs(it.index - page) < 3.5f }.sortedByDescending { abs(it.middle) }

/** Se o ponto cai dentro do polígono (toque numa prateleira inclinada). */
internal fun inside(px: Float, py: Float, polygon: List<Pair<Float, Float>>): Boolean {
    var result = false
    var j = polygon.lastIndex
    for (i in polygon.indices) {
        val (xi, yi) = polygon[i]
        val (xj, yj) = polygon[j]
        if ((yi > py) != (yj > py) && px < (xj - xi) * (py - yi) / (yj - yi) + xi) result = !result
        j = i
    }
    return result
}
