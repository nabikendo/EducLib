package com.example.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.NoPhotography
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import androidx.compose.ui.unit.height
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.desk.ScanReply
import com.example.glass.glassSource
import com.example.glass.rememberGlassState
import com.example.network.IsbnLookup
import com.example.room.CoverThumb
import com.example.room.rememberCoverArt
import com.example.security.DeskMode
import com.example.ui.AppPrefs
import com.example.ui.EducDialog
import com.example.ui.EducField
import com.example.ui.EducLoading
import com.example.ui.GlassState
import com.example.ui.ScanTarget
import com.example.ui.glass
import com.example.ui.isExpressive
import com.example.ui.loadShelfCover
import com.example.ui.rememberOpaqueGlass
import com.example.ui.theme.Appearance
import com.example.ui.theme.EducPalette
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Quanto a resposta fica na tela quando não pede nada da pessoa. */
private const val REPLY_MS = 4_000L
/** O tempo de ver que o último livro foi lido, antes de a câmera fechar sozinha. */
private const val DONE_MS = 1_300L

/**
 * A câmera que lê códigos, na tela inteira: o visor é uma pílula nítida, e o resto da imagem fica desfocado. Cada código lido
 * vai para [onCode], e [reply] é a resposta que aparece numa pílula no alto. A câmera continua aberta até [onClose].
 *
 * Tudo aqui é escuro, também no tema claro: o fundo é a imagem da câmera, e uma barra branca em cima dela ofusca.
 * [waiting]: a tela de trás está perguntando alguma coisa, e nada é lido até ela ter a resposta.
 */
@Composable
internal fun CodeCamera(target: ScanTarget, reply: ScanReply?, onCode: (String) -> Unit, onClose: () -> Unit, waiting: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val camera = remember { CameraState() }
    val filter = remember { ReadFilter() }
    val permission = rememberCameraPermission()
    var typing by rememberSaveable { mutableStateOf(false) }
    var readingPhoto by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<ScanReply?>(null) }
    val latest by rememberUpdatedState(onCode)
    LaunchedEffect(reply) { if (reply != null) shown = reply }

    fun use(code: String) { filter.keep(code, SystemClock.elapsedRealtime()); latest(code) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo ->
        if (photo != null) scope.launch {
            readingPhoto = true
            val code = readPhotoCode(context, photo, if (target.isbn) target.formats else emptySet())
            readingPhoto = false
            if (code != null) use(code) else shown = ScanReply("Não achei um código nesta foto", "Tente uma foto mais de perto, com o código inteiro.", ScanReply.Kind.PROBLEM, next = shown?.next, tally = shown?.tally)
        }
    }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, scrimAlpha = 0f, windowTitle = "Câmera")) {
        CameraWindow()
        CameraStage(
            target, camera, permission, shown, readingPhoto,
            onRead = { code, format ->
                if (filter.accept(code, format, SystemClock.elapsedRealtime(), waiting || typing || readingPhoto || shown?.done == true)) latest(code)
            },
            onPhoto = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onType = { typing = true }, onClose = onClose
        )
    }
    if (typing) TypeCodeDialog(target, onDismiss = { typing = false }) { typing = false; use(it) }
}

/** A janela da câmera: barras do sistema transparentes e com letra clara, e tela sempre acesa. No balcão as barras continuam escondidas. */
@Composable
private fun CameraWindow() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        (view.parent as? DialogWindowProvider)?.window?.let { window ->
            @Suppress("DEPRECATION") run {
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
            val bars = WindowCompat.getInsetsController(window, view)
            bars.isAppearanceLightStatusBars = false
            bars.isAppearanceLightNavigationBars = false
            if (DeskMode.active) {
                bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                bars.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun CameraStage(
    target: ScanTarget, camera: CameraState, permission: CameraPermission, reply: ScanReply?, readingPhoto: Boolean,
    onRead: (String, com.google.zxing.BarcodeFormat?) -> Unit, onPhoto: () -> Unit, onType: () -> Unit, onClose: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val palette = remember(Appearance.accent, Appearance.style, Appearance.mode, Appearance.systemColors) { Appearance.palette(context, dark = true) }
    val plain = rememberOpaqueGlass()
    val still = AppPrefs.motionReduced(context)
    val feed = LocalCameraFeed.current
    val equipped = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    val working = equipped && permission.granted && !camera.failed
    val glass = rememberGlassState()
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    // ------------------------------------------------------------------ A resposta e o aviso de que o código foi lido
    var replyOn by remember { mutableStateOf(false) }
    val flash = remember { Animatable(0f) }
    val stay = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(REPLY_MS, containsText = true) ?: REPLY_MS
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(reply) {
        if (reply == null) return@LaunchedEffect
        replyOn = true
        when {
            !target.many || reply.kind == ScanReply.Kind.AGAIN -> AppPrefs.vibrateOnly(context)
            reply.kind == ScanReply.Kind.PROBLEM -> AppPrefs.problemFeedback(view)
            else -> AppPrefs.confirmFeedback(context, view)
        }
        launch { flash.snapTo(1f); flash.animateTo(0f, tween(900)) }
        when {
            reply.done -> { delay(DONE_MS); close() }
            // Com um botão, ou com um problema para resolver, ela espera a próxima leitura.
            reply.action == null && reply.kind != ScanReply.Kind.PROBLEM -> { delay(stay); replyOn = false }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).semantics { paneTitle = "Câmera" }.testTag("camera")) {
        val layout = cameraLayout(maxWidth, maxHeight, with(density) { bars.getTop(density).toDp() }, with(density) { bars.getBottom(density).toDp() }, density.fontScale)
        val pill = with(density) { layout.pill.let { Rect(it.left.toPx(), it.top.toPx(), it.right.toPx(), it.bottom.toPx()) } }
        // O visor nasce pequeno, como a pílula da câmera da frente, e abre até o tamanho dele.
        val grow = remember { Animatable(if (still) 1f else 0f) }
        LaunchedEffect(working) { if (working) grow.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 230f)) }
        val seed = with(density) { Rect(pill.center - Offset(44.dp.toPx(), 15.dp.toPx()), androidx.compose.ui.geometry.Size(88.dp.toPx(), 30.dp.toPx())) }
        val hole = { lerp(seed, pill, grow.value) }

        Box(Modifier.fillMaxSize().then(if (plain || isExpressive) Modifier else Modifier.glassSource(glass))) {
            if (working) Viewfinder(camera, hole, blurred = !plain) {
                // Um pouco além da borda, para o código encostado nela também valer.
                val edge = with(density) { 8.dp.roundToPx() }
                feed(camera, IntRect(pill.left.roundToInt() - edge, pill.top.roundToInt() - edge, pill.right.roundToInt() + edge, pill.bottom.roundToInt() + edge), target.formats, onRead)
            } else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(palette.surfaceAlt, palette.paper))))
        }

        if (working) {
            val tone = when (reply?.kind) { ScanReply.Kind.PROBLEM -> palette.dangerText; ScanReply.Kind.AGAIN -> palette.warnText; else -> palette.okText }
            Rim(hole, tone) { flash.value }
            val top = (camera.maxZoom ?: 1f).coerceAtMost(MAX_PINCH)
            Box(Modifier.fillMaxSize().pointerInput(top) { detectTransformGestures { _, _, by, _ -> if (by != 1f) camera.zoom = (camera.zoom * by).coerceIn(1f, top) } })
            Box(Modifier.offset(y = layout.pill.bottom + GAP).fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.TopCenter) {
                Crossfade(if (readingPhoto) "Lendo a foto…" else reply?.next ?: target.prompt, label = "dica") { text ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (readingPhoto) EducLoading(size = 20.dp, color = Color.White)
                        Text(text, style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.widthIn(max = 440.dp).testTag("camera_dica"))
                    }
                }
            }
        } else CameraProblem(
            palette,
            when { !equipped -> Trouble.NONE; !permission.granted -> if (permission.blocked) Trouble.BLOCKED else Trouble.DENIED; else -> Trouble.FAILED },
            onClick = { if (permission.granted) camera.retry() else permission.ask() },
            Modifier.align(Alignment.Center).windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)).padding(horizontal = 32.dp)
        )

        // ------------------------------------------------------------------ A camada de vidro
        val piece = GlassPiece(glass, palette, opaque = plain || isExpressive)
        Box(Modifier.fillMaxSize().windowInsetsPadding(bars).padding(EDGE)) {
            Box(
                Modifier.size(CLOSE).then(piece.surface(CircleShape)).clip(CircleShape).clickable(role = Role.Button, onClick = onClose).testTag("fechar_camera"),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Outlined.Close, contentDescription = "Fechar a câmera", tint = palette.ink, modifier = Modifier.size(24.dp)) }

            AnimatedVisibility(
                replyOn && reply != null,
                Modifier.align(Alignment.TopCenter).padding(top = if (layout.beside) 0.dp else CLOSE + GAP, start = if (layout.beside) CLOSE + GAP else 4.dp, end = if (layout.beside) CLOSE + GAP else 4.dp),
                enter = if (still) fadeIn() else fadeIn() + slideInVertically(spring(dampingRatio = 0.7f, stiffness = 420f)) { -it } + scaleIn(spring(dampingRatio = 0.7f, stiffness = 420f), initialScale = 0.86f),
                exit = if (still) fadeOut() else fadeOut() + slideOutVertically { -it / 2 }
            ) {
                // Guarda a última para ela não sumir antes de a pílula terminar de sair.
                var last by remember { mutableStateOf(reply) }
                if (reply != null) last = reply
                last?.let { ReplyPill(it, piece, still, layout.stacked, onClose) }
            }

            val tally = reply?.tally?.takeIf { target.many }
            if (layout.low) Row(Modifier.align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(GAP), verticalAlignment = Alignment.CenterVertically) {
                CameraBar(target, camera, working, piece, onPhoto, onType, Modifier.weight(1f, fill = false))
                FinishButton(tally, palette, still, onClose)
            } else Column(Modifier.align(Alignment.BottomCenter), verticalArrangement = Arrangement.spacedBy(GAP), horizontalAlignment = Alignment.CenterHorizontally) {
                FinishButton(tally, palette, still, onClose)
                CameraBar(target, camera, working, piece, onPhoto, onType, Modifier)
            }
        }
    }
}

/** Com os dedos dá para aproximar mais do que com o botão. */
private const val MAX_PINCH = 5f

/** Cada peça que flutua sobre a câmera usa o mesmo vidro escuro. */
private class GlassPiece(val glass: GlassState, val palette: EducPalette, val opaque: Boolean) {
    @Composable fun surface(shape: androidx.compose.ui.graphics.Shape): Modifier = Modifier.glass(glass, shape, elevation = 10.dp, palette = palette, opaque = opaque)
}

// ---------------------------------------------------------------------------------------------
// O visor
// ---------------------------------------------------------------------------------------------

/** O desfoque é feito numa cópia quatro vezes menor: fica igual aos olhos e custa dezesseis vezes menos. */
private const val SHRINK = 4f
/** Escuro o bastante para a letra branca se ler mesmo com uma folha de papel na frente da câmera. */
private val VEIL = Color.Black.copy(alpha = 0.56f)

/** A imagem da câmera, nítida dentro de [hole] e desfocada fora. */
@Composable
private fun Viewfinder(camera: CameraState, hole: () -> Rect, blurred: Boolean, image: @Composable () -> Unit) {
    val sharp = rememberGraphicsLayer()
    val soft = rememberGraphicsLayer()
    val dark by animateFloatAsState(if (camera.live) 0f else 1f, tween(320), label = "imagem da câmera chega")
    Box(Modifier.fillMaxSize().then(if (!blurred) Modifier else Modifier.drawWithContent { sharp.record { this@drawWithContent.drawContent() }; drawLayer(sharp) })) {
        image()
        Spacer(Modifier.fillMaxSize().drawBehind { if (dark > 0f) drawRect(Color.Black, alpha = dark) })
    }
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val radius = 26.dp.toPx() / SHRINK
        if (blurred) soft.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        val small = IntSize(ceil(size.width / SHRINK).toInt().coerceAtLeast(1), ceil(size.height / SHRINK).toInt().coerceAtLeast(1))
        val path = Path()
        onDrawBehind {
            if (blurred) soft.record(size = small) { scale(1f / SHRINK, pivot = Offset.Zero) { drawLayer(sharp) } }
            path.rewind()
            hole().let { path.addRoundRect(RoundRect(it, CornerRadius(it.height / 2))) }
            clipPath(path, ClipOp.Difference) {
                if (blurred) scale(SHRINK, pivot = Offset.Zero) { drawLayer(soft) }
                drawRect(VEIL)
            }
        }
    })
}

/** O contorno do visor: a luz na borda do vidro e, quando um código é lido, um clarão na cor do resultado. */
@Composable
private fun Rim(hole: () -> Rect, tone: Color, flash: () -> Float) {
    Spacer(Modifier.fillMaxSize().drawBehind {
        val at = hole()
        val round = CornerRadius(at.height / 2)
        val light = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.95f), 0.5f to Color.White.copy(alpha = 0.28f), 1f to Color.White.copy(alpha = 0.7f),
            start = at.topLeft, end = at.bottomRight
        )
        drawRoundRect(light, at.topLeft, at.size, round, style = Stroke(1.5.dp.toPx()))
        val shine = flash()
        if (shine > 0f) {
            drawRoundRect(tone.copy(alpha = 0.30f * shine), at.topLeft, at.size, round, style = Stroke(14.dp.toPx()))
            drawRoundRect(tone.copy(alpha = shine), at.topLeft, at.size, round, style = Stroke(4.dp.toPx()))
        }
    })
}

// ---------------------------------------------------------------------------------------------
// As peças de vidro
// ---------------------------------------------------------------------------------------------

/** A resposta de uma leitura: capa, título, situação e, às vezes, um botão. */
@Composable
private fun ReplyPill(reply: ScanReply, piece: GlassPiece, still: Boolean, narrow: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val palette = piece.palette
    val art = rememberCoverArt { book, height -> loadShelfCover(context, book, height) }
    // Uma resposta nova com a pílula já aberta dá um pulinho: com o texto igual, seria a única pista.
    val pop = remember { Animatable(1f) }
    LaunchedEffect(reply) { if (!still) { pop.snapTo(0.95f); pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 600f)) } }
    val (icon, tone) = when (reply.kind) {
        ScanReply.Kind.OK -> Icons.Outlined.CheckCircle to palette.okText
        ScanReply.Kind.AGAIN -> Icons.Outlined.Info to palette.warnText
        ScanReply.Kind.PROBLEM -> Icons.Outlined.ErrorOutline to palette.dangerText
    }
    val shape = RoundedCornerShape(38.dp)
    val open = reply.onOpen?.let { go -> Modifier.clickable(onClickLabel = "Ver a ficha") { onClose(); go() } } ?: Modifier
    val action: @Composable (Modifier) -> Unit = { modifier ->
        reply.action?.let {
            Button(
                onClick = { onClose(); it.run() }, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp), modifier = modifier.heightIn(min = 48.dp).testTag("camera_acao")
            ) { Text(it.label, maxLines = 1, softWrap = false) }
        }
    }
    Column(
        Modifier.widthIn(max = 560.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.then(piece.surface(shape)).clip(shape).then(open)
            .padding(horizontal = 16.dp, vertical = 8.dp).testTag("camera_resposta")
    ) {
        Row(Modifier.heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val book = reply.book
            if (book != null) CoverThumb(art, book, Modifier.height(58.dp))
            Column(Modifier.weight(1f, fill = reply.action != null).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(reply.title, style = MaterialTheme.typography.titleMedium, color = palette.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(icon, contentDescription = null, tint = tone, modifier = Modifier.padding(top = 1.dp).size(18.dp))
                    if (reply.detail.isNotEmpty()) Text(reply.detail, style = MaterialTheme.typography.bodyMedium, color = palette.ink, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!narrow) action(Modifier)
        }
        if (narrow) action(Modifier.padding(top = 6.dp, bottom = 4.dp).fillMaxWidth())
    }
}

/** Fecha a câmera depois de ler vários. Só aparece quando há alguma coisa lida, e diz quanto. */
@Composable
private fun FinishButton(tally: String?, palette: EducPalette, still: Boolean, onClick: () -> Unit) {
    var last by remember { mutableStateOf(tally) }
    if (tally != null) last = tally
    AnimatedVisibility(
        tally != null,
        enter = if (still) fadeIn() else fadeIn() + scaleIn(spring(dampingRatio = 0.6f, stiffness = 500f), initialScale = 0.8f),
        exit = if (still) fadeOut() else fadeOut() + scaleOut()
    ) {
        Button(
            onClick = onClick, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
            modifier = Modifier.heightIn(min = FINISH).testTag("camera_concluir")
        ) {
            Icon(Icons.Outlined.Done, contentDescription = null, modifier = Modifier.size(20.dp))
            Text("Concluir · ${last.orEmpty()}", style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun CameraBar(target: ScanTarget, camera: CameraState, working: Boolean, piece: GlassPiece, onPhoto: () -> Unit, onType: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val palette = piece.palette
    val flash = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) }
    val max = camera.maxZoom ?: 3f // quase toda câmera aproxima: o botão já nasce no lugar e só sai se esta não fizer isso
    val items = listOf(working && flash, working && zoomSteps(max).size > 1, target.gallery, true).count { it }
    Row(
        modifier.widthIn(max = ITEM * items + 12.dp).fillMaxWidth().height(BAR * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)).then(piece.surface(RoundedCornerShape(50))).padding(5.dp).testTag("camera_barra"),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (working && flash) BarItem(
            "Lanterna", palette, lit = camera.torch,
            press = Modifier.toggleable(camera.torch, role = Role.Switch) { camera.torch = it }.testTag("camera_lanterna")
        ) { Icon(if (camera.torch) Icons.Filled.FlashlightOn else Icons.Outlined.FlashlightOn, contentDescription = null, tint = it, modifier = Modifier.size(24.dp)) }
        if (working && zoomSteps(max).size > 1) BarItem(
            "Zoom", palette, lit = false,
            press = Modifier.clickable(role = Role.Button, onClickLabel = "Aproximar") { camera.zoom = nextZoom(camera.zoom, max) }.semantics { stateDescription = zoomText(camera.zoom) }.testTag("camera_zoom")
        ) { Text(zoomText(camera.zoom), color = it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { }) }
        if (target.gallery) BarItem("Foto", palette, lit = false, press = Modifier.clickable(role = Role.Button, onClickLabel = "Ler o código de uma foto", onClick = onPhoto).testTag("camera_foto")) {
            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = it, modifier = Modifier.size(24.dp))
        }
        BarItem("Digitar", palette, lit = false, press = Modifier.clickable(role = Role.Button, onClickLabel = "Digitar o código", onClick = onType).testTag("camera_digitar")) {
            Icon(Icons.Outlined.Keyboard, contentDescription = null, tint = it, modifier = Modifier.size(24.dp))
        }
    }
}

private val ITEM = 96.dp

@Composable
private fun RowScope.BarItem(label: String, palette: EducPalette, lit: Boolean, press: Modifier, icon: @Composable (Color) -> Unit) {
    val back by animateColorAsState(if (lit) palette.accent else palette.accent.copy(alpha = 0f), label = "ligado")
    val ink = if (lit) palette.onAccent else palette.ink
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50)).background(back).then(press).padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.heightIn(min = 26.dp), contentAlignment = Alignment.Center) { icon(ink) }
        Text(
            label, color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize, stepSize = 0.5.sp)
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Sem câmera, sem permissão e código digitado
// ---------------------------------------------------------------------------------------------

private enum class Trouble(val icon: ImageVector, val title: String, val text: String, val button: String?) {
    DENIED(Icons.Outlined.PhotoCamera, "O EducLib precisa da câmera", "Ela só lê os códigos dos livros e das carteirinhas. Nenhuma foto é guardada.", "Permitir a câmera"),
    BLOCKED(Icons.Outlined.NoPhotography, "A câmera está bloqueada", "Nos ajustes do Android, abra Permissões e libere a câmera para o EducLib. Enquanto isso, dá para digitar o código.", "Abrir os ajustes do Android"),
    FAILED(Icons.Outlined.NoPhotography, "A câmera não abriu", "Outro app pode estar usando a câmera. Feche-o e tente de novo.", "Tentar de novo"),
    NONE(Icons.Outlined.NoPhotography, "Este aparelho não tem câmera", "Digite o número que fica embaixo das barras.", null)
}

@Composable
private fun CameraProblem(palette: EducPalette, trouble: Trouble, onClick: () -> Unit, modifier: Modifier) {
    Column(modifier.widthIn(max = 420.dp).testTag("camera_problema"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(trouble.icon, contentDescription = null, tint = palette.muted, modifier = Modifier.size(40.dp))
        Text(trouble.title, style = MaterialTheme.typography.titleLarge, color = palette.ink, textAlign = TextAlign.Center)
        Text(trouble.text, style = MaterialTheme.typography.bodyLarge, color = palette.muted, textAlign = TextAlign.Center)
        if (trouble.button != null) Button(
            onClick = onClick, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
            modifier = Modifier.padding(top = 6.dp).heightIn(min = 52.dp).testTag("camera_resolver")
        ) { Text(trouble.button) }
    }
}

private class CameraPermission(val granted: Boolean, val blocked: Boolean, val ask: () -> Unit)

/** Pede a câmera ao abrir. Quem disse não duas vezes só muda isso nos ajustes do Android, e então é para lá que o botão leva. */
@Composable
private fun rememberCameraPermission(): CameraPermission {
    val context = LocalContext.current
    fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(allowed()) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        granted = yes
        blocked = !yes && context.activity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA) } == false
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    LifecycleResumeEffect(Unit) { granted = allowed(); onPauseOrDispose { } }
    return CameraPermission(granted, blocked) {
        if (!blocked) launcher.launch(Manifest.permission.CAMERA)
        else runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.activity(); else -> null }

/** Para o código riscado ou rasgado, que a câmera não lê. */
@Composable
private fun TypeCodeDialog(target: ScanTarget, onDismiss: () -> Unit, onUse: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var wrong by rememberSaveable { mutableStateOf(false) }
    fun use() { if (target.isbn && IsbnLookup.isbnFrom(text) == null) wrong = true else onUse(text.trim()) }
    EducDialog(
        onDismiss, if (target.isbn) "Digitar o ISBN" else "Digitar o código", subtitle = target.typed, maxWidth = 440.dp,
        actions = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") }
            Button(onClick = ::use, enabled = text.isNotBlank(), modifier = Modifier.heightIn(min = 48.dp).testTag("usar_codigo")) { Text("Usar") }
        }
    ) {
        EducField(
            if (target.isbn) "ISBN" else "Código", text, { text = it.take(80); wrong = false }, Modifier.testTag("campo_codigo"), isError = wrong,
            supportingText = if (wrong) "Confira o número: o ISBN tem 10 ou 13 dígitos." else null
        )
    }
}
