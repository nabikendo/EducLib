package com.example.camera

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntRect
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.robolectric.Shadows.shadowOf

/** Uma câmera de mentira: uma mesa com um livro, o código de barras no meio do visor e as leituras que o teste manda. */
internal class FakeCamera(private val bright: Boolean = false, private val maxZoom: Float = 4f) {
    var read: (String, BarcodeFormat?) -> Unit = { _, _ -> }
        private set
    var pill = IntRect.Zero
        private set
    var state: CameraState? = null
        private set
    var formats = emptySet<BarcodeFormat>()
        private set

    val feed: CameraFeed = { camera, at, wanted, onRead ->
        read = onRead; pill = at; state = camera; formats = wanted
        LaunchedEffect(Unit) { camera.live = true; camera.maxZoom = maxZoom }
        Box(Modifier.fillMaxSize().drawBehind { scene(at, bright) })
    }
}

/** Um aparelho com câmera, lanterna e a permissão já dada, ou não. */
internal fun ComponentActivity.equip(camera: Boolean = true, flash: Boolean = true, allowed: Boolean = true) {
    shadowOf(packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_ANY, camera)
    shadowOf(packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_FLASH, flash)
    shadowOf(applicationContext as Application).run { if (allowed) grantPermissions(Manifest.permission.CAMERA) else denyPermissions(Manifest.permission.CAMERA) }
}

/** Quantas colunas o código tem e onde fica cada barra. As colunas vizinhas saem juntas: uma a uma, sobra um risco claro no meio da barra. */
internal fun barsOf(text: String, format: BarcodeFormat): Pair<Int, List<IntRange>> {
    val code = MultiFormatWriter().encode(text, format, 0, 0)
    val bars = ArrayList<IntRange>()
    for (x in 0 until code.width) if (code[x, 0]) { if (bars.lastOrNull()?.last == x - 1) bars += bars.removeAt(bars.lastIndex).first..x else bars += x..x }
    return code.width to bars
}

private fun DrawScope.scene(pill: IntRect, bright: Boolean) {
    val table = if (bright) listOf(Color(0xFFF7F4EE), Color(0xFFE9E3D8)) else listOf(Color(0xFFB98A5B), Color(0xFF7A5232))
    drawRect(Brush.linearGradient(table, Offset.Zero, Offset(size.width, size.height)))
    repeat(26) { i -> drawRect(Color.Black.copy(alpha = if (bright) 0.02f else 0.06f), Offset(0f, size.height * i / 26f), Size(size.width, size.height / 80f)) }
    val middle = Offset(pill.center.x.toFloat(), pill.center.y.toFloat())
    rotate(-7f, middle) {
        val w = pill.width * 1.04f; val h = w * 1.42f
        val book = Offset(middle.x - w * 0.58f, middle.y - h * 0.72f)
        drawRoundRect(Color.Black.copy(alpha = 0.35f), book + Offset(14f, 22f), Size(w, h), CornerRadius(18f))
        drawRoundRect(if (bright) Color.White else Color(0xFF1F4E5F), book, Size(w, h), CornerRadius(18f))
        drawRoundRect(Color(0xFFE2A33B), book + Offset(w * .08f, h * .07f), Size(w * .84f, h * .1f), CornerRadius(8f))
        repeat(9) { i -> drawRoundRect((if (bright) Color.Black else Color.White).copy(alpha = .75f), book + Offset(w * .08f, h * (.22f + i * .035f)), Size(w * (if (i % 4 == 3) .5f else .82f), h * .012f), CornerRadius(6f)) }
        val (modules, bars) = barsOf("9788535914849", BarcodeFormat.EAN_13)
        val label = Size(w * .56f, w * .27f)
        val at = middle - Offset(label.width / 2, label.height / 2)
        drawRoundRect(Color.White, at - Offset(label.width * .07f, label.height * .1f), Size(label.width * 1.14f, label.height * 1.3f), CornerRadius(10f))
        val unit = label.width / modules
        for (b in bars) drawRect(Color.Black, at + Offset(b.first * unit, 0f), Size((b.last - b.first + 1) * unit, label.height))
    }
}
