package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.BuildConfig
import java.util.Locale

/** Idioma escolhido dentro do app. SISTEMA segue o Android. */
enum class AppLanguage(val label: String, val tag: String?) {
    SISTEMA("Automático", null),
    PORTUGUES("Português", "pt-BR"),
    ENGLISH("English", "en")
}

/**
 * Preferências gerais da padronização: economia, movimento, sons, vibração, privacidade na tela,
 * taxa de atualização e idioma. Ficam neste aparelho, sem dado de leitor nenhum.
 *
 * Sensível é opt-in: privacidade na tela começa desligada. Sons e vibração começam ligados porque
 * o bipe da leitura de códigos já existia; quem não quer, desliga em Ajustes.
 */
object AppPrefs {
    private const val PREFS = "educlib_padronizacao"

    var economy by mutableStateOf(false)
        private set
    var reduceMotion by mutableStateOf(false)
        private set
    var sounds by mutableStateOf(true)
        private set
    var vibration by mutableStateOf(true)
        private set
    /** Esconde o conteúdo nos apps recentes (e bloqueia captura) mesmo sem o bloqueio do app. */
    var privacyScreen by mutableStateOf(false)
        private set
    /** true = limitar a tela a 60 Hz; false = usar o máximo que o aparelho oferece (90/120 Hz). */
    var cap60Hz by mutableStateOf(false)
        private set
    var language by mutableStateOf(AppLanguage.SISTEMA)
        private set
    var onboardingSeen by mutableStateOf(false)
        private set
    /** A fila de lombadas no alto do Acervo, aberta ou recolhida. */
    var spineRow by mutableStateOf(true)
        private set
    /** Quantos livros estavam sem capa quando a pessoa fechou o aviso das capas. */
    var coversDismissed by mutableStateOf(0)
        private set
    /** Quantos livros havia para conferir quando a pessoa fechou o aviso deles. */
    var checksDismissed by mutableStateOf(0)
        private set
    /** Ao emprestar, abre a etiqueta para imprimir. */
    var loanLabel by mutableStateOf(true)
        private set
    /** A primeira etiqueta livre da folha adesiva, a partir de 0. */
    var labelStart by mutableStateOf(0)
        private set
    /** O tamanho da carteirinha escolhido da última vez. */
    var cardFormat by mutableStateOf(com.example.print.CardFormat.TICKET)
        private set
    /** Ao abrir um livro que não tem resumo, procura um na internet. */
    var findSummaries by mutableStateOf(true)
        private set
    /** No tablet, o menu fica ao lado. O padrão é embaixo, como no celular. */
    var sideMenu by mutableStateOf(false)
        private set

    private var loaded = false

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        economy = prefs.getBoolean("economia", false)
        reduceMotion = prefs.getBoolean("reduzir_movimento", false)
        sounds = prefs.getBoolean("sons", true)
        vibration = prefs.getBoolean("vibracao", true)
        privacyScreen = prefs.getBoolean("privacidade_tela", false)
        cap60Hz = prefs.getBoolean("limitar_60hz", false)
        language = runCatching { AppLanguage.valueOf(prefs.getString("idioma", null)!!) }
            .getOrDefault(AppLanguage.SISTEMA)
        onboardingSeen = prefs.getBoolean("boas_vindas_vistas", false)
        spineRow = prefs.getBoolean("fila_acervo", true)
        coversDismissed = prefs.getInt("capas_dispensadas", 0)
        checksDismissed = prefs.getInt("conferencias_dispensadas", 0)
        loanLabel = prefs.getBoolean("etiqueta_emprestimo", true)
        labelStart = prefs.getInt("etiqueta_posicao", 0).coerceIn(0, com.example.print.SheetKind.LABELS.perPage - 1)
        cardFormat = if (prefs.getBoolean("carteirinha_cartao", false)) com.example.print.CardFormat.BANK else com.example.print.CardFormat.TICKET
        findSummaries = prefs.getBoolean("buscar_resumos", true)
        sideMenu = prefs.getBoolean("menu_ao_lado", false)
        loaded = true
    }

    private fun save(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("economia", economy)
            .putBoolean("reduzir_movimento", reduceMotion)
            .putBoolean("sons", sounds)
            .putBoolean("vibracao", vibration)
            .putBoolean("privacidade_tela", privacyScreen)
            .putBoolean("limitar_60hz", cap60Hz)
            .putString("idioma", language.name)
            .putBoolean("boas_vindas_vistas", onboardingSeen)
            .putBoolean("fila_acervo", spineRow)
            .putInt("capas_dispensadas", coversDismissed)
            .putInt("conferencias_dispensadas", checksDismissed)
            .putBoolean("etiqueta_emprestimo", loanLabel)
            .putInt("etiqueta_posicao", labelStart)
            .putBoolean("carteirinha_cartao", cardFormat == com.example.print.CardFormat.BANK)
            .putBoolean("buscar_resumos", findSummaries)
            .putBoolean("menu_ao_lado", sideMenu)
            .apply()
    }

    fun setEconomy(context: Context, value: Boolean) { economy = value; save(context); (context as? Activity)?.let(::applyRefreshRate) }
    fun setReduceMotion(context: Context, value: Boolean) { reduceMotion = value; save(context) }
    fun setSounds(context: Context, value: Boolean) { sounds = value; save(context) }
    fun setVibration(context: Context, value: Boolean) { vibration = value; save(context) }
    fun setPrivacyScreen(context: Context, value: Boolean) {
        privacyScreen = value; save(context)
        (context as? Activity)?.let { com.example.security.AppLock.protectWindow(it) }
    }
    fun setCap60Hz(context: Context, value: Boolean) { cap60Hz = value; save(context); (context as? Activity)?.let(::applyRefreshRate) }
    fun setLanguage(context: Context, value: AppLanguage) { language = value; save(context) }
    fun setSpineRow(context: Context, value: Boolean) { spineRow = value; save(context) }
    fun setCoversDismissed(context: Context, value: Int) { coversDismissed = value; save(context) }
    fun setChecksDismissed(context: Context, value: Int) { checksDismissed = value; save(context) }
    fun setLoanLabel(context: Context, value: Boolean) { loanLabel = value; save(context) }
    fun setLabelStart(context: Context, value: Int) { labelStart = value; save(context) }
    fun setCardFormat(context: Context, value: com.example.print.CardFormat) { cardFormat = value; save(context) }
    fun setFindSummaries(context: Context, value: Boolean) { findSummaries = value; save(context) }
    fun setSideMenu(context: Context, value: Boolean) { sideMenu = value; save(context) }
    fun markOnboardingSeen(context: Context) { onboardingSeen = true; save(context) }

    /** Movimento reduzido por escolha, por economia ou porque o Android está sem animações. */
    fun motionReduced(context: Context): Boolean {
        if (reduceMotion || economy) return true
        val scale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        return scale == 0f
    }

    fun powerSaveOn(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true

    // -----------------------------------------------------------------------------------------
    // Taxa de atualização (90/120 Hz)
    // -----------------------------------------------------------------------------------------

    data class DisplayModeInfo(val id: Int, val width: Int, val height: Int, val refreshRate: Float)

    /**
     * Qual modo pedir ao Android: o mais rápido na mesma resolução da tela atual, sem passar do
     * limite quando a economia (do app ou do Android) está ligada ou a pessoa limitou a 60 Hz.
     * Aparelho de 60 Hz continua em 60 Hz: nada é forçado além do que a tela oferece.
     */
    internal fun chooseDisplayMode(
        modes: List<DisplayModeInfo>,
        currentWidth: Int,
        currentHeight: Int,
        limit60: Boolean
    ): DisplayModeInfo? {
        val sameResolution = modes.filter { it.width == currentWidth && it.height == currentHeight }
            .ifEmpty { modes }
        if (sameResolution.isEmpty()) return null
        val cap = if (limit60) 60.5f else Float.MAX_VALUE
        return sameResolution.filter { it.refreshRate <= cap }.maxByOrNull { it.refreshRate }
            ?: sameResolution.minByOrNull { it.refreshRate }
    }

    /** Aplica a taxa escolhida na janela. Chamado ao abrir e ao mudar economia/limite. */
    fun applyRefreshRate(activity: Activity) {
        if (!loaded) load(activity)
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display
            else @Suppress("DEPRECATION") activity.windowManager.defaultDisplay
        display ?: return
        val current = display.mode
        val modes = display.supportedModes.map {
            DisplayModeInfo(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate)
        }
        val limit60 = cap60Hz || economy || powerSaveOn(activity)
        val chosen = chooseDisplayMode(modes, current.physicalWidth, current.physicalHeight, limit60) ?: return
        val attrs = activity.window.attributes
        if (attrs.preferredDisplayModeId != chosen.id) {
            attrs.preferredDisplayModeId = chosen.id
            activity.window.attributes = attrs
        }
    }

    /** A maior taxa que a tela oferece na resolução atual, para mostrar em Ajustes. */
    fun maxRefreshRate(context: Context): Float {
        val activity = context as? Activity ?: return 60f
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display
            else @Suppress("DEPRECATION") activity.windowManager.defaultDisplay
        display ?: return 60f
        val current = display.mode
        return display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxOfOrNull { it.refreshRate } ?: current.refreshRate
    }

    // -----------------------------------------------------------------------------------------
    // Canal de atualização: Play Store ou GitHub
    // -----------------------------------------------------------------------------------------

    /**
     * true quando quem atualiza é a Play Store: build `play` ou instalação vinda da Play.
     * Nesse caso o atualizador do GitHub não aparece nem procura versão (a Play cuida disso,
     * e a permissão de instalar apps nem vai no build `play`).
     */
    fun updatesViaPlay(context: Context): Boolean =
        isPlayChannel(BuildConfig.UPDATE_CHANNEL, installerPackage(context))

    internal fun isPlayChannel(buildChannel: String, installer: String?): Boolean =
        buildChannel == "play" || installer == "com.android.vending"

    private fun installerPackage(context: Context): String? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(context.packageName)
        }
    }.getOrNull()

    // -----------------------------------------------------------------------------------------
    // Idioma
    // -----------------------------------------------------------------------------------------

    /** O contexto com o idioma escolhido, para usar em attachBaseContext (antes do tamanho da letra). */
    fun withLanguage(base: Context): Context {
        val tag = base.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("idioma", null)
            ?.let { name -> runCatching { AppLanguage.valueOf(name) }.getOrNull() }
            ?.tag ?: return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    /**
     * true quando os textos traduzidos devem sair em inglês. Só com English escolhido:
     * no Automático o app fica em português (idioma principal), mesmo num Android em
     * inglês — senão os menus mudavam de idioma sozinhos e o resto continuava em pt.
     */
    fun english(context: Context): Boolean = language == AppLanguage.ENGLISH

    // -----------------------------------------------------------------------------------------
    // Sons e vibração de confirmação
    // -----------------------------------------------------------------------------------------

    /** Só vibração, para quem está lendo um código só e vê o resultado na hora. */
    fun vibrateOnly(context: Context) {
        if (vibration) vibrate(context)
    }

    private fun vibrate(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
            } ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION") vibrator.vibrate(35)
            }
        }
    }

    /** Confirmação curta de uma ação que deu certo (empréstimo, devolução, código lido). */
    fun confirmFeedback(context: Context, view: View? = null) {
        if (vibration) {
            if (view != null) {
                view.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
                    else HapticFeedbackConstants.KEYBOARD_TAP
                )
            } else {
                vibrate(context)
            }
        }
        if (sounds) beep(ToneGenerator.TONE_PROP_BEEP2, 90)
    }

    /** A leitura não valeu. Soa diferente da confirmação: quem lê uma pilha de livros olha para eles, e não para a tela. */
    fun problemFeedback(view: View) {
        if (vibration) view.performHapticFeedback(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
        if (sounds) beep(ToneGenerator.TONE_PROP_NACK, 220)
    }

    private fun beep(kind: Int, millis: Int) {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 35)
            tone.startTone(kind, millis)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, millis + 210L)
        }
    }
}

/** Texto nos dois idiomas do app. A tradução cobre menus e telas novas; o resto segue em português. */
internal fun tr(context: Context, pt: String, en: String): String =
    if (AppPrefs.english(context)) en else pt

