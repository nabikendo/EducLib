package com.example.ui

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.ui.theme.Appearance
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diagnóstico para suporte: versão, aparelho, tela, tema, canal e contagens.
 * Nunca leva nome, turma, telefone, foto ou título: só números e o estado do app,
 * para a pessoa poder mandar sem expor aluno nenhum. A tela mostra o texto antes de enviar.
 */
internal object Diagnostics {

    fun text(
        context: Context,
        bookCount: Int,
        borrowerCount: Int,
        openLoanCount: Int,
        overdueCount: Int
    ): String {
        val whenText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(Date())
        val channel = if (AppPrefs.updatesViaPlay(context)) "Play Store" else "GitHub"
        fun permission(name: String): String =
            if (ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED) "sim" else "não"
        return buildString {
            appendLine("EducLib — diagnóstico (sem dados de leitores)")
            appendLine("Gerado em: $whenText")
            appendLine("Versão: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Canal de atualização: $channel")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Aparelho: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Tela: até ${"%.0f".format(Locale.ROOT, AppPrefs.maxRefreshRate(context))} Hz" +
                if (AppPrefs.cap60Hz || AppPrefs.economy) ", limitada a 60 Hz" else "")
            appendLine("Tema: ${Appearance.style.label}, modo ${Appearance.mode.label}, cor ${Appearance.accent.label}" +
                if (Appearance.systemColors) ", cores do sistema" else "")
            appendLine("Letra: ${Appearance.textSize.label}")
            appendLine("Economia do app: ${if (AppPrefs.economy) "ligada" else "desligada"}; " +
                "economia do Android: ${if (AppPrefs.powerSaveOn(context)) "ligada" else "desligada"}")
            appendLine("Bloqueio do app: ${if (com.example.security.AppLock.enabled) "ligado" else "desligado"}; " +
                "privacidade na tela: ${if (AppPrefs.privacyScreen) "ligada" else "desligada"}")
            appendLine("Permissões — câmera: ${permission(android.Manifest.permission.CAMERA)}; " +
                "notificações: ${permission(android.Manifest.permission.POST_NOTIFICATIONS)}")
            appendLine("Acervo: $bookCount livros; leitores cadastrados: $borrowerCount; " +
                "empréstimos abertos: $openLoanCount; atrasados: $overdueCount")
            append("Nenhum nome, turma, telefone, foto ou título vai neste texto.")
        }
    }
}

/**
 * Cópia só das configurações (aparência, teclado, lembretes, economia, idioma, ícone):
 * um arquivo de texto simples, sem nenhum dado da biblioteca. Serve para levar o jeito
 * do app para outro aparelho sem mexer no acervo — a cópia completa continua na tela de backup.
 */
internal object SettingsBackup {
    private const val HEADER = "educlib-configuracoes"
    private const val VERSION = 1

    fun encode(values: Map<String, String>): String = buildString {
        appendLine("$HEADER=$VERSION")
        values.toSortedMap().forEach { (key, value) -> appendLine("$key=$value") }
    }

    /** null quando o arquivo não é uma cópia de configurações do EducLib. */
    fun decode(text: String): Map<String, String>? {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.firstOrNull()?.startsWith("$HEADER=") != true) return null
        val version = lines.first().substringAfter('=').toIntOrNull() ?: return null
        if (version > VERSION) return null
        return lines.drop(1).mapNotNull { line ->
            val at = line.indexOf('=')
            if (at <= 0) null else line.substring(0, at) to line.substring(at + 1)
        }.toMap()
    }

    fun currentValues(context: Context): Map<String, String> = mapOf(
        "estilo" to Appearance.style.name,
        "modo" to Appearance.mode.name,
        "cor" to Appearance.accent.name,
        "cores_sistema" to Appearance.systemColors.toString(),
        "sem_transparencia" to Appearance.reduceTransparency.toString(),
        "tamanho_letra" to Appearance.textSize.name,
        "teclado" to KeyboardSettings.theme.name,
        "icone" to AppIconChoices.atual(context).name,
        "lembretes" to com.example.reminders.LoanReminderSettings.isEnabled(context).toString(),
        "lembrete_minuto" to com.example.reminders.LoanReminderSettings.minuteOfDay(context).toString(),
        "economia" to AppPrefs.economy.toString(),
        "reduzir_movimento" to AppPrefs.reduceMotion.toString(),
        "sons" to AppPrefs.sounds.toString(),
        "vibracao" to AppPrefs.vibration.toString(),
        "privacidade_tela" to AppPrefs.privacyScreen.toString(),
        "limitar_60hz" to AppPrefs.cap60Hz.toString(),
        "idioma" to AppPrefs.language.name,
        "buscar_resumos" to AppPrefs.findSummaries.toString(),
        "menu_ao_lado" to AppPrefs.sideMenu.toString()
    )

    /**
     * Aplica o que reconhecer e ignora o resto. Devolve quantas configurações valeram.
     * Não liga lembretes sem a permissão de notificações nem mexe em bloqueio/senha.
     */
    fun apply(context: Context, values: Map<String, String>): Int {
        var applied = 0
        fun <T : Enum<T>> enumValue(key: String, entries: Array<T>, use: (T) -> Unit) {
            val raw = values[key] ?: return
            entries.firstOrNull { it.name == raw }?.let { use(it); applied++ }
        }
        fun boolValue(key: String, use: (Boolean) -> Unit) {
            values[key]?.toBooleanStrictOrNull()?.let { use(it); applied++ }
        }
        enumValue("estilo", com.example.ui.theme.AppStyle.entries.toTypedArray()) { Appearance.setStyle(context, it) }
        enumValue("modo", com.example.ui.theme.AppMode.entries.toTypedArray()) { Appearance.setMode(context, it) }
        enumValue("cor", com.example.ui.theme.EducAccent.entries.toTypedArray()) { Appearance.setAccent(context, it) }
        boolValue("cores_sistema") { if (it) Appearance.useSystemColors(context) }
        boolValue("sem_transparencia") { Appearance.setReduceTransparency(context, it) }
        enumValue("tamanho_letra", com.example.ui.theme.TextSize.entries.toTypedArray()) { Appearance.setTextSize(context, it) }
        enumValue("teclado", com.example.keyboard.KeyboardTheme.entries.toTypedArray()) { KeyboardSettings.set(context, it) }
        enumValue("icone", AppIconChoices.Opcao.entries.toTypedArray()) { AppIconChoices.escolher(context, it) }
        values["lembrete_minuto"]?.toIntOrNull()?.let {
            com.example.reminders.LoanReminderSettings.setMinuteOfDay(context, it); applied++
        }
        boolValue("lembretes") { want ->
            val granted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!want || granted) com.example.reminders.LoanReminderSettings.setEnabled(context, want)
        }
        boolValue("economia") { AppPrefs.setEconomy(context, it) }
        boolValue("reduzir_movimento") { AppPrefs.setReduceMotion(context, it) }
        boolValue("sons") { AppPrefs.setSounds(context, it) }
        boolValue("vibracao") { AppPrefs.setVibration(context, it) }
        boolValue("privacidade_tela") { AppPrefs.setPrivacyScreen(context, it) }
        boolValue("limitar_60hz") { AppPrefs.setCap60Hz(context, it) }
        enumValue("idioma", AppLanguage.entries.toTypedArray()) { AppPrefs.setLanguage(context, it) }
        boolValue("buscar_resumos") { AppPrefs.setFindSummaries(context, it) }
        boolValue("menu_ao_lado") { AppPrefs.setSideMenu(context, it) }
        return applied
    }
}
