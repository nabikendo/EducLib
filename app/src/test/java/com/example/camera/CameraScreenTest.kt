package com.example.camera

import android.Manifest
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import com.example.data.BookEntity
import com.example.desk.ScanReply
import com.example.ui.AppPrefs
import com.example.ui.ScanTarget
import com.example.ui.rememberCodeScanner
import com.example.ui.rememberLiveScanner
import com.example.ui.theme.LibraryPaper
import com.example.ui.theme.MyApplicationTheme
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.zxing.BarcodeFormat
import java.io.File
import java.io.InputStream
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock

/** A tela da câmera, com uma câmera de mentira. A de verdade é aberta num emulador, em CameraOnDeviceTest (androidTest). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class CameraScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val camera = FakeCamera()
    private var reply by mutableStateOf<ScanReply?>(null)
    private var waiting by mutableStateOf(false)
    private val codes = mutableListOf<String>()
    private var closed = 0
    private val dom = BookEntity(id = 1, title = "Dom Casmurro", author = "Machado de Assis", isbn = "9788535914849", genre = "Romance", year = 1899, location = "", photoPath = null, totalQuantity = 3, availableQuantity = 2)

    @After fun putBack() { AppPrefs.setEconomy(rule.activity.applicationContext, false) }

    /** O que a galeria e o pedido de permissão respondem. */
    private var photo: Uri? = null
    private var allows = true
    private val answers = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                if (contract is ActivityResultContracts.PickVisualMedia) dispatchResult(requestCode, photo)
                else { if (allows) rule.activity.equip(); dispatchResult(requestCode, allows) }
            }
        }
    }

    private fun show(feed: CameraFeed = camera.feed, content: @Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalCameraFeed provides feed, LocalActivityResultRegistryOwner provides answers) {
                MyApplicationTheme { Box(Modifier.fillMaxSize().background(LibraryPaper)); content() }
            }
        }
        rule.waitForIdle()
    }
    private fun open(target: ScanTarget, feed: CameraFeed = camera.feed) =
        show(feed) { CodeCamera(target, reply, onCode = { codes += it }, onClose = { closed++ }, waiting = waiting) }

    private fun exists(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun says(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(condition: () -> Boolean) = rule.waitUntil(10_000) { rule.waitForIdle(); condition() }
    private fun tap(tag: String) { rule.onNodeWithTag(tag).performClick(); rule.waitForIdle() }
    /** O tempo de trocar o livro na frente da câmera. */
    private fun nextBook() = ShadowSystemClock.advanceBy(Duration.ofMillis(ReadFilter.REST_MS + 20))
    private fun answer(what: ScanReply) { reply = what; rule.waitForIdle() }
    private fun shot(name: String) {
        // Aqui a janela só é desenhada na hora da foto, e é ao desenhar que a capa é pedida: a primeira foto pede, e a segunda já a mostra.
        fun take() = rule.onAllNodes(isDialog()).onLast().captureRoboImage("build/telas/camera_$name.png")
        take(); repeat(4) { Thread.sleep(25); rule.waitForIdle() }; take()
    }
    private fun found(action: Boolean = true) = ScanReply(
        dom.title, "2 de 3 disponíveis", book = dom, next = "Para ver outro livro, aponte para o código dele", action = if (action) ScanReply.Action("Emprestar") { codes += "emprestar" } else null, onOpen = { codes += "ficha" }
    )

    @Test fun aBookIsShownWithItsButton_andStaysUntilTheNextOne() {
        rule.activity.equip(); open(ScanTarget.CATALOG)
        assertTrue(says("Aponte para o código do livro")); shot("celular")
        camera.read(dom.isbn, BarcodeFormat.EAN_13); camera.read(dom.isbn, BarcodeFormat.EAN_13)
        assertEquals("a câmera repete o mesmo código, mas só um vale", listOf(dom.isbn), codes)
        answer(found()); shot("celular_livro")
        rule.mainClock.advanceTimeBy(20_000); rule.waitForIdle()
        assertTrue("com um botão, a resposta espera", exists("camera_resposta") && !exists("camera_concluir"))
        tap("camera_acao")
        assertEquals(listOf(dom.isbn, "emprestar"), codes); assertEquals("fecha antes de emprestar", 1, closed)
    }

    @Test fun tappingTheBook_opensItsPage() {
        rule.activity.equip(); open(ScanTarget.CATALOG); answer(found())
        rule.onNodeWithTag("camera_resposta").performClick(); rule.waitForIdle()
        assertEquals(listOf("ficha"), codes); assertEquals(1, closed)
    }

    @Test fun severalBooks_oneAfterTheOther_andThenFinish() {
        rule.activity.equip(); open(ScanTarget.DESK)
        assertFalse("sem nada lido, não há o que concluir", exists("camera_concluir"))
        camera.read(dom.isbn, BarcodeFormat.EAN_13)
        answer(ScanReply(dom.title, "Para Ana Souza", book = dom, next = "Leia outro livro ou toque em Concluir", tally = "1 livro"))
        assertTrue(says("Leia outro livro ou toque em Concluir") && says("Concluir · 1 livro")); shot("varios")
        // Sem nada para decidir, a resposta sai em 4 segundos, e a contagem fica.
        rule.mainClock.advanceTimeBy(4_600); rule.waitForIdle()
        assertTrue(!exists("camera_resposta") && exists("camera_concluir"))
        answer(ScanReply("Iracema", "Não tem exemplar disponível", ScanReply.Kind.PROBLEM, next = "Leia outro livro ou toque em Concluir", tally = "1 livro")); shot("problema")
        rule.mainClock.advanceTimeBy(20_000); rule.waitForIdle()
        assertTrue("um problema espera a pessoa ler", exists("camera_resposta"))
        tap("camera_concluir"); assertEquals(1, closed)
    }

    @Test fun theLastBook_closesTheCameraByItself() {
        rule.activity.equip(); open(ScanTarget.DESK)
        answer(ScanReply(dom.title, "Era o último livro de Ana Souza", book = dom, tally = "2 livros", done = true))
        camera.read("9788535902778", BarcodeFormat.EAN_13)
        assertTrue("já acabou: não lê mais nada", codes.isEmpty())
        rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
        assertEquals(1, closed)
    }

    @Test fun nothingIsRead_whileTheScreenBehindIsAsking() {
        rule.activity.equip(); waiting = true; open(ScanTarget.INVENTORY)
        camera.read(dom.isbn, BarcodeFormat.EAN_13); assertTrue(codes.isEmpty())
        waiting = false; rule.waitForIdle()
        camera.read(dom.isbn, BarcodeFormat.EAN_13); assertEquals(listOf(dom.isbn), codes)
    }

    @Test fun torchAndZoom() {
        rule.activity.equip(); open(ScanTarget.CATALOG)
        rule.onNodeWithTag("camera_lanterna").assertIsOff(); tap("camera_lanterna"); rule.onNodeWithTag("camera_lanterna").assertIsOn()
        assertTrue(camera.state!!.torch)
        assertEquals(listOf(2f, 3f, 1f), List(3) { tap("camera_zoom"); camera.state!!.zoom })
        tap("camera_zoom"); shot("lanterna")
    }

    @Test fun withoutFlashOrZoom_thoseButtonsAreNotThere() {
        rule.activity.equip(flash = false); open(ScanTarget.DESK.copy(gallery = false), FakeCamera(maxZoom = 1f).feed)
        assertFalse(exists("camera_lanterna") || exists("camera_zoom") || exists("camera_foto")); assertTrue(exists("camera_digitar"))
    }

    @Test fun thePermission_isAskedOnOpening_andAgainFromTheButton() {
        rule.activity.equip(allowed = false); allows = false
        shadowOf(rule.activity.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.CAMERA, true)
        open(ScanTarget.CATALOG)
        assertTrue(says("O EducLib precisa da câmera") && exists("camera_digitar") && !exists("camera_lanterna")); shot("permissao")
        allows = true; tap("camera_resolver")
        assertFalse(exists("camera_problema")); assertTrue(camera.state!!.live)
    }

    @Test fun aBlockedCamera_pointsToTheAndroidSettings() {
        rule.activity.equip(allowed = false); allows = false
        open(ScanTarget.CATALOG)
        assertTrue(says("A câmera está bloqueada")); tap("camera_resolver")
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(rule.activity).nextStartedActivity.action)
    }

    @Test fun withoutACamera_orWithItBusy_theCodeCanStillBeTyped() {
        rule.activity.equip(); open(ScanTarget.CATALOG)
        rule.runOnIdle { camera.state!!.failed = true }; rule.waitForIdle()
        assertTrue(says("A câmera não abriu") && exists("camera_digitar") && exists("camera_foto")); shot("falhou")
        tap("camera_resolver"); assertFalse(exists("camera_problema")); assertEquals(1, camera.state!!.attempt)
    }

    @Test fun aDeviceWithoutACamera() {
        rule.activity.equip(camera = false); open(ScanTarget.CATALOG)
        assertTrue(says("Este aparelho não tem câmera") && exists("camera_digitar") && !exists("camera_resolver"))
    }

    @Test fun aCodeFromAPhoto() {
        rule.activity.equip(); open(ScanTarget.DESK)
        answer(ScanReply(dom.title, "Na lista", tally = "1 livro"))
        photo = Uri.fromFile(File(rule.activity.cacheDir, "sem-codigo.jpg").apply { outputStream().use { android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) } })
        tap("camera_foto"); waitFor { says("Não achei um código nesta foto") }
        assertTrue("o que já foi lido continua contado", says("Concluir · 1 livro") && codes.isEmpty())
        photo = Uri.fromFile(File(rule.activity.cacheDir, "livro.png").apply {
            val page = android.graphics.Bitmap.createBitmap(700, 400, android.graphics.Bitmap.Config.ARGB_8888)
            val (modules, bars) = barsOf(dom.isbn, BarcodeFormat.EAN_13)
            val canvas = android.graphics.Canvas(page).apply { drawColor(android.graphics.Color.WHITE) }
            for (b in bars) canvas.drawRect(60f + b.first * 580f / modules, 60f, 60f + (b.last + 1) * 580f / modules, 340f, android.graphics.Paint())
            outputStream().use { page.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        })
        tap("camera_foto"); waitFor { codes == listOf(dom.isbn) }
        camera.read(dom.isbn, BarcodeFormat.EAN_13)
        assertEquals("o livro da foto na frente da câmera não conta outra vez", listOf(dom.isbn), codes)
        photo = null; tap("camera_foto"); assertEquals("voltar da galeria sem escolher não muda nada", 1, codes.size)
    }

    @Test fun whileAPhotoIsRead_theCameraWaits() {
        rule.activity.equip(); open(ScanTarget.CATALOG)
        val ready = CountDownLatch(1)
        photo = Uri.parse("content://fotos/da-nuvem").also { slow ->
            shadowOf(rule.activity.contentResolver).registerInputStreamSupplier(slow) { object : InputStream() { override fun read(): Int { ready.await(20, TimeUnit.SECONDS); return -1 } } }
        }
        tap("camera_foto"); waitFor { says("Lendo a foto…") }; shot("foto")
        camera.read(dom.isbn, BarcodeFormat.EAN_13); rule.waitForIdle(); assertTrue(codes.isEmpty())
        ready.countDown(); waitFor { says("Não achei um código nesta foto") }
    }

    @Test fun oneShot_waitsForABook_andClosesWithIt() {
        rule.activity.equip()
        lateinit var scan: (ScanTarget) -> Unit
        show { scan = rememberCodeScanner { codes += it } }
        assertFalse(exists("camera"))
        rule.runOnIdle { scan(ScanTarget.BOOK_ISBN) }; rule.waitForIdle()
        assertEquals("só o código de livro", setOf(BarcodeFormat.EAN_13), camera.formats)
        camera.read("7891000100103", BarcodeFormat.EAN_13); rule.waitForIdle()
        assertTrue("um produto qualquer não fecha a câmera", exists("camera") && says("Este código não é de livro") && codes.isEmpty())
        nextBook()
        camera.read(dom.isbn, BarcodeFormat.EAN_13); rule.waitForIdle()
        assertEquals(listOf(dom.isbn), codes); assertFalse(exists("camera"))
        rule.runOnIdle { scan(ScanTarget.CATALOG) }; rule.waitForIdle()
        assertFalse("abre limpa, sem o aviso da vez passada", exists("camera_resposta"))
        tap("fechar_camera"); assertFalse(exists("camera")); assertEquals(1, codes.size)
    }

    @Test fun live_keepsReading_untilClosed() {
        rule.activity.equip()
        lateinit var scan: () -> Unit
        show { scan = rememberLiveScanner(ScanTarget.DESK) { codes += it; ScanReply("Livro ${codes.size}", tally = "${codes.size} livros") } }
        rule.runOnIdle { scan() }; rule.waitForIdle()
        camera.read(dom.isbn, BarcodeFormat.EAN_13); rule.waitForIdle(); nextBook()
        camera.read("9788535902778", BarcodeFormat.EAN_13); rule.waitForIdle()
        assertTrue(says("Livro 2") && says("Concluir · 2 livros"))
        tap("camera_concluir"); assertFalse(exists("camera"))
    }

    // ------------------------------------------------------------------ Imagens, para olhar

    @Test @Config(qualifiers = "w1280dp-h800dp-hdpi") fun tablet() {
        rule.activity.equip(); open(ScanTarget.DESK)
        answer(ScanReply(dom.title, "Para Ana Souza", book = dom, next = "Leia outro livro ou toque em Concluir", tally = "3 livros")); shot("tablet")
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land-xhdpi") fun landscape() {
        rule.activity.equip(); open(ScanTarget.DESK)
        answer(ScanReply(dom.title, "Para Ana Souza", book = dom, next = "Leia outro livro ou toque em Concluir", tally = "3 livros")); shot("deitado")
    }

    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.8f) fun bigText_onASmallPhone() {
        rule.activity.equip(); open(ScanTarget.CATALOG); answer(found()); shot("letra_grande")
        rule.onNodeWithTag("camera_acao").assertIsDisplayed(); rule.onNodeWithTag("camera_digitar").assertIsDisplayed()
    }

    @Test fun brightScene() {
        rule.activity.equip(); open(ScanTarget.CATALOG, FakeCamera(bright = true).feed); answer(found()); shot("claro")
    }

    @Test fun economy_hasNoBlur() {
        AppPrefs.setEconomy(rule.activity.applicationContext, true)
        rule.activity.equip(); open(ScanTarget.CATALOG, FakeCamera(bright = true).feed); answer(found()); shot("economia")
    }
}
