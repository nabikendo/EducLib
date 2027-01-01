package com.example.camera

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.TextureView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.AppDatabase
import com.example.data.BookEntity
import com.example.data.BorrowerEntity
import com.example.data.LibraryRepository
import com.example.desk.ScanReply
import com.example.ui.CatalogTab
import com.example.ui.LibraryViewModel
import com.example.ui.ScanTarget
import com.example.ui.theme.MyApplicationTheme
import com.google.zxing.BarcodeFormat
import java.io.File
import java.util.Collections
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A câmera num Android de verdade (job "device-tests" do CI): a câmera do aparelho abre e é solta ao fechar, e o desfoque em
 * volta do visor acompanha a imagem, o que só a placa de vídeo mostra. As fotos da tela vão para o relatório do job.
 */
@RunWith(AndroidJUnit4::class)
class CameraOnDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private var reply by mutableStateOf<ScanReply?>(null)
    private var open by mutableStateOf(true)
    private val codes = mutableListOf<String>()
    private val dom = BookEntity(id = 1, title = "Dom Casmurro", author = "Machado de Assis", isbn = "9788535914849", genre = "", year = 1899, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 2)

    @Before fun allow() = automation.grantRuntimePermission(rule.activity.packageName, Manifest.permission.CAMERA)

    private fun show(target: ScanTarget, feed: CameraFeed) {
        rule.setContent {
            CompositionLocalProvider(LocalCameraFeed provides feed) {
                MyApplicationTheme { if (open) CodeCamera(target, reply, onCode = { codes += it }, onClose = { open = false }) }
            }
        }
        rule.waitForIdle()
    }

    private fun exists(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun says(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun bounds(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow.let { Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
    private fun screen(): Bitmap = automation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
    private fun keep(name: String, image: Bitmap) {
        val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        runCatching { File(folder).apply { mkdirs() }.resolve("$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } }.onFailure { Log.w("CameraOnDevice", "foto não guardada", it) }
    }

    /** Quanto um ponto difere do vizinho, em média: alto numa imagem nítida com listras, quase nada numa desfocada. */
    private fun Bitmap.detail(at: Rect): Double {
        var sum = 0L; var count = 0
        for (y in at.top until at.bottom step 3) for (x in at.left until at.right - 1) { sum += abs(Color.green(getPixel(x, y)) - Color.green(getPixel(x + 1, y))); count++ }
        return sum.toDouble() / count.coerceAtLeast(1)
    }
    private fun Bitmap.mean(at: Rect): Triple<Int, Int, Int> {
        var r = 0L; var g = 0L; var b = 0L; var count = 0
        for (y in at.top until at.bottom step 2) for (x in at.left until at.right step 2) { val p = getPixel(x, y); r += Color.red(p); g += Color.green(p); b += Color.blue(p); count++ }
        return Triple((r / count).toInt(), (g / count).toInt(), (b / count).toInt())
    }

    /** Espera até 30 segundos e, se não der certo, guarda a tela e diz o que havia nela. */
    private fun eventually(what: String, seen: () -> String, check: () -> Boolean) {
        runCatching { rule.waitUntil(what, 30_000, check) }.onFailure { keep("camera_erro", screen()); throw AssertionError("$what: ${seen()}", it) }
    }

    /** As câmeras que algum app está usando agora, segundo o Android. */
    private class CamerasInUse(context: Context) : CameraManager.AvailabilityCallback() {
        private val manager = context.getSystemService(CameraManager::class.java)
        private val busy: MutableSet<String> = Collections.synchronizedSet(HashSet())
        val count = manager.cameraIdList.size
        val any get() = busy.isNotEmpty()
        init { manager.registerAvailabilityCallback(this, Handler(Looper.getMainLooper())) }
        fun stop() = manager.unregisterAvailabilityCallback(this)
        override fun onCameraAvailable(cameraId: String) { busy -= cameraId }
        override fun onCameraUnavailable(cameraId: String) { busy += cameraId }
    }

    @Test fun theDeviceCamera_fillsTheScreen_andIsReleasedOnClosing() {
        val cameras = CamerasInUse(rule.activity)
        lateinit var state: CameraState
        var pill = Rect()
        show(ScanTarget.CATALOG) { camera, at, formats, onRead ->
            state = camera; pill = Rect(at.left, at.top, at.right, at.bottom)
            DeviceCamera(camera, at, formats, onRead)
        }
        if (cameras.count == 0) { assertTrue(says("Este aparelho não tem câmera") || says("A câmera não abriu")); return }
        val now = { "ao vivo ${state.live}, falhou ${state.failed}, em uso ${cameras.any}, dentro do visor ${screen().mean(pill)}" }
        eventually("a câmera abre", now) { state.live && state.maxZoom != null && cameras.any }
        val image = screen()
        assertEquals("a janela cobre a tela inteira, também embaixo das barras do sistema", Rect(0, 0, image.width, image.height), bounds("camera"))
        eventually("a imagem da câmera aparece no visor", now) { rule.waitForIdle(); screen().mean(pill).toList().max() > 12 }
        keep("camera_de_verdade", screen())

        if (state.maxZoom!! >= 2f) { rule.onNodeWithTag("camera_zoom").performClick(); rule.waitForIdle(); assertEquals(2f, state.zoom, 0f) }
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        eventually("com outro app na frente, a câmera é solta", now) { !cameras.any }
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        eventually("de volta ao app, ela abre de novo", now) { state.live && cameras.any }
        assertTrue("aproximar não derruba a câmera", !state.failed)

        rule.onNodeWithTag("fechar_camera").performClick(); rule.waitForIdle()
        eventually("fechada, a câmera é solta", now) { !cameras.any }
        cameras.stop()
    }

    /** Uma imagem de listras no mesmo tipo de camada que a câmera usa. */
    private class Stripes(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
        @Volatile var tint = Color.rgb(255, 120, 40)
        init { surfaceTextureListener = this }
        fun draw() {
            val canvas: Canvas = lockCanvas() ?: return
            canvas.drawColor(Color.BLACK)
            val paint = Paint().apply { color = tint }
            for (x in 0 until width step 8) canvas.drawRect(x.toFloat(), 0f, x + 4f, height.toFloat(), paint)
            unlockCanvasAndPost(canvas)
        }
        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) = draw()
        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = draw()
        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture) = true
        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
    }

    @Test fun aroundThePill_theImageIsBlurred_andFollowsTheCamera() {
        var stripes: Stripes? = null
        var pill = Rect()
        show(ScanTarget.CATALOG) { camera, at, _, _ ->
            pill = Rect(at.left, at.top, at.right, at.bottom)
            LaunchedEffect(Unit) { camera.live = true; camera.maxZoom = 1f }
            AndroidView({ context -> Stripes(context).also { stripes = it } }, Modifier.fillMaxSize())
        }
        reply = ScanReply(dom.title, "2 de 3 disponíveis", book = dom, action = ScanReply.Action("Emprestar") {})
        rule.waitForIdle()
        fun look(): Triple<Bitmap, Rect, Rect> {
            val image = screen()
            val inside = Rect(pill).apply { inset(width() / 4, height() / 4) }
            // O pedaço livre entre a frase e a barra de baixo.
            val around = Rect(image.width / 6, bounds("camera_dica").bottom + 6, image.width * 5 / 6, bounds("camera_barra").top - 16)
            return Triple(image, inside, around)
        }
        fun until(what: String, check: (Bitmap, Rect, Rect) -> Boolean) = eventually(
            what, { look().let { (image, inside, around) -> "dentro ${image.mean(inside)} listras ${image.detail(inside)}; fora ${image.mean(around)} listras ${image.detail(around)}" } }
        ) { look().let { (image, inside, around) -> check(image, inside, around) } }

        until("listras nítidas dentro do visor e apagadas fora") { image, inside, around -> image.detail(inside) > 25 && image.detail(around) < 3 }
        until("em volta, a mesma cor mais escura") { image, inside, around -> image.mean(around).let { it.first in 12 until image.mean(inside).first } }
        keep("camera_laranja", screen())
        // Outro quadro: se o desfoque ficasse parado no primeiro, a cor em volta não mudaria.
        rule.runOnUiThread { stripes!!.apply { tint = Color.rgb(40, 120, 255); draw() } }
        until("o desfoque acompanha a imagem nova") { image, inside, around -> image.mean(inside).let { it.third > it.first } && image.mean(around).let { it.third > it.first + 10 } }
        keep("camera_azul", screen())
    }

    @Test fun aTypedCode_isCheckedAndUsed() {
        show(ScanTarget.BOOK_ISBN) { camera, _, _, _ -> LaunchedEffect(Unit) { camera.live = true } }
        rule.onNodeWithTag("camera_digitar").performClick()
        rule.onNodeWithTag("campo_codigo").performTextInput("123")
        rule.onNodeWithTag("usar_codigo").performClick()
        rule.onNodeWithText("Confira o número: o ISBN tem 10 ou 13 dígitos.").assertExists()
        assertTrue(codes.isEmpty())
        rule.onNodeWithTag("campo_codigo").performTextReplacement("978-85-359-1484-9")
        rule.onNodeWithTag("usar_codigo").performClick(); rule.waitForIdle()
        assertEquals(listOf("978-85-359-1484-9"), codes)
        assertTrue("quem abriu a câmera decide o que fazer com o código", exists("camera"))
    }

    @Test fun fromTheCatalog_lendOpensTheLoanWithTheBook() {
        val repository = LibraryRepository(androidx.room.Room.inMemoryDatabaseBuilder(rule.activity, AppDatabase::class.java).build())
        runBlocking { repository.insertBook(dom.copy(id = 0)); repository.insertBorrower(BorrowerEntity(name = "Ana Souza", type = "Aluno", identifier = "2024001", classRoom = "8º A")) }
        val model = LibraryViewModel(repository)
        var read: (String, BarcodeFormat?) -> Unit = { _, _ -> }
        rule.setContent {
            CompositionLocalProvider(LocalCameraFeed provides { camera, _, _, onRead -> read = onRead; LaunchedEffect(Unit) { camera.live = true } }) {
                MyApplicationTheme { CatalogTab(model, onAddBookClick = {}, onEditBookClick = {}) }
            }
        }
        rule.waitUntil(10_000) { model.allBooks.value.isNotEmpty() && exists("scanner_station_button") }
        rule.onNodeWithTag("scanner_station_button").performClick(); rule.waitForIdle()
        rule.runOnUiThread { read(dom.isbn, BarcodeFormat.EAN_13) }; rule.waitForIdle()
        assertTrue(says("2 de 3 disponíveis"))
        rule.onNodeWithTag("camera_acao").performClick(); rule.waitForIdle()
        assertTrue("o empréstimo abre com o livro já escolhido", !exists("camera") && exists("confirmar_emprestimo") && says("Dom Casmurro"))
    }
}
