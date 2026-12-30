package com.example.security

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Bloqueio do app com a digital, o rosto ou o PIN do próprio Android. O EducLib não guarda senha
 * nenhuma: quem confere é o sistema, que também limita as tentativas.
 */
object AppLock {
    private const val PREFS = "educlib_seguranca"
    private const val KEY = "bloqueio"
    /** Tempo para ir ao WhatsApp ou escolher uma foto e voltar sem precisar desbloquear. */
    internal const val GRACE_MS = 60_000L

    var enabled by mutableStateOf(false)
        private set
    var locked by mutableStateOf(false)
        private set
    private var loaded = false
    private var leftAt: Long? = null

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        enabled = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
        locked = enabled
    }

    /** O bloqueio usa a tela de bloqueio do aparelho; sem PIN, padrão ou senha nele, não há o que pedir. */
    fun isAvailable(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    fun onBackground(now: Long = SystemClock.elapsedRealtime()) { leftAt = now }

    fun onForeground(now: Long = SystemClock.elapsedRealtime()) {
        // No modo balcão quem está com o app é o monitor, que não tem o PIN: ler códigos com a câmera por mais
        // de um minuto trancaria a tela. O balcão já não abre o resto do app, e abrir do zero continua pedindo.
        if (!DeskMode.active && shouldLock(enabled, leftAt, now)) locked = true
        leftAt = null
    }

    internal fun shouldLock(enabled: Boolean, leftAt: Long?, now: Long) =
        enabled && leftAt != null && now - leftAt >= GRACE_MS

    fun unlock(activity: FragmentActivity, onProblem: (String) -> Unit) {
        // Se a proteção do aparelho foi removida, não há mais como conferir. Quem removeu precisou do PIN antigo.
        if (!isAvailable(activity)) { locked = false; return }
        ask(activity, "Desbloquear o EducLib", onProblem) { locked = false }
    }

    /**
     * Confirma que é o dono do aparelho antes de [onSuccess], mesmo com o bloqueio do app desligado. Sem PIN no
     * aparelho não há o que conferir, e segue direto: senão ninguém mais sairia do modo balcão.
     */
    fun confirm(activity: FragmentActivity, title: String, onProblem: (String) -> Unit, onSuccess: () -> Unit) {
        if (!isAvailable(activity)) onSuccess() else ask(activity, title, onProblem, onSuccess = onSuccess)
    }

    /** Ligar e desligar também pedem confirmação: senão, bastaria o app aberto para tirar a proteção. */
    fun change(activity: FragmentActivity, value: Boolean, onResult: (Boolean) -> Unit = {}, onProblem: (String) -> Unit) {
        ask(activity, if (value) "Ligar o bloqueio" else "Desligar o bloqueio", onProblem, onStopped = { onResult(false) }) {
            enabled = value
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
            protectWindow(activity)
            onResult(true)
        }
    }

    /**
     * Com o bloqueio ligado — ou com a privacidade na tela ligada por escolha (opt-in, sem
     * precisar do bloqueio) — os nomes dos alunos não aparecem na lista de apps recentes
     * e a captura de tela é bloqueada nos Android antigos.
     */
    fun protectWindow(activity: Activity) {
        val hide = enabled || com.example.ui.AppPrefs.privacyScreen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.setRecentsScreenshotEnabled(!hide)
            if (hide) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else if (hide) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun ask(activity: FragmentActivity, title: String, onProblem: (String) -> Unit, onStopped: () -> Unit = {}, onSuccess: () -> Unit) {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val cancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED || errorCode == BiometricPrompt.ERROR_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON
                if (!cancelled) onProblem(errString.toString())
                onStopped()
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle("Use a digital, o rosto ou o PIN deste aparelho.")
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()
        runCatching { prompt.authenticate(info) }
            .onFailure { onProblem("O Android não conseguiu abrir a verificação. Tente de novo."); onStopped() }
    }
}
